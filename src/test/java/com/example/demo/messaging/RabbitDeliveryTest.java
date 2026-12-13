package com.example.demo.messaging;

import com.example.demo.config.RabbitConfig;
import com.example.demo.messaging.dto.LeafStatsMessage;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@Testcontainers
@SpringBootTest(classes = RabbitDeliveryTest.BrokerConfig.class, properties = {
    "messaging.consumer.retry.max-attempts=3",
    "messaging.consumer.retry.initial-delay=50ms",
    "messaging.consumer.retry.max-delay=100ms"
})
class RabbitDeliveryTest {
    @Container
    static final GenericContainer<?> broker = new GenericContainer<>("rabbitmq:4.1-alpine")
        .withEnv("RABBITMQ_DEFAULT_USER", "testuser")
        .withEnv("RABBITMQ_DEFAULT_PASS", "local-test-only")
        .withExposedPorts(5672)
        .waitingFor(Wait.forLogMessage(".*Server startup complete.*\\n", 1));

    @Configuration
    @Import({RabbitConfig.class, LeafStatsListener.class})
    static class BrokerConfig {
        @Bean
        CachingConnectionFactory connectionFactory() {
            var factory = new CachingConnectionFactory(broker.getHost(), broker.getMappedPort(5672));
            factory.setUsername("testuser");
            factory.setPassword("local-test-only");
            return factory;
        }

        @Bean
        RabbitAdmin admin(CachingConnectionFactory factory) {
            return new RabbitAdmin(factory);
        }
    }

    @Autowired RabbitTemplate rabbit;
    @MockitoBean LeafStatsService scores;

    private LeafStatsMessage event(long id, LeafStatsEventType type) {
        return new LeafStatsMessage(UUID.randomUUID(), id, 11L, 3L, type, Instant.now());
    }

    @Test
    void routesBothKindsOfVoteAndRetriesATransientFailure() {
        doThrow(new IllegalStateException("temporary")).doNothing()
            .when(scores).recalculateLikesCount(42L);
        rabbit.convertAndSend(RabbitConfig.EXCHANGE, RabbitConfig.LEAF_LIKED_ROUTING_KEY,
            event(42L, LeafStatsEventType.LIKED));
        rabbit.convertAndSend(RabbitConfig.EXCHANGE, RabbitConfig.LEAF_UNLIKED_ROUTING_KEY,
            event(43L, LeafStatsEventType.UNLIKED));
        verify(scores, timeout(10000)).recalculateLikesCount(43L);
        verify(scores, times(2)).recalculateLikesCount(42L);
        assertThat(rabbit.receive(RabbitConfig.LEAF_STATS_DLQ, 250)).isNull();
    }

    @Test
    void deadLettersTheOriginalEventAfterThreeUnsuccessfulAttempts() {
        doThrow(new IllegalStateException("persistent")).when(scores).recalculateLikesCount(44L);
        LeafStatsMessage failed = event(44L, LeafStatsEventType.LIKED);
        rabbit.convertAndSend(RabbitConfig.EXCHANGE, RabbitConfig.LEAF_LIKED_ROUTING_KEY, failed);

        Message dead = rabbit.receive(RabbitConfig.LEAF_STATS_DLQ, 10000);
        assertThat(dead).isNotNull();
        assertThat(dead.getMessageProperties().getHeaders()).containsKey("x-death");
        assertThat(new String(dead.getBody(), java.nio.charset.StandardCharsets.UTF_8))
            .contains(failed.eventId().toString());
        verify(scores, times(3)).recalculateLikesCount(44L);
    }
}
