package com.example.demo.config;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.MessageConverter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class RabbitConfigTest {

    @Test
    void rabbitTemplate_publishesMessagesAsMandatory() {
        RabbitConfig rabbitConfig = new RabbitConfig();
        RabbitTemplate rabbitTemplate = rabbitConfig.rabbitTemplate(
                mock(ConnectionFactory.class),
                mock(MessageConverter.class)
        );

        assertThat(rabbitTemplate.isMandatoryFor(mock(Message.class)))
                .isTrue();
    }

    @Test
    void applicationQueues_routeRejectedMessagesToDedicatedDeadLetterQueues() {
        RabbitConfig rabbitConfig = new RabbitConfig();

        assertDeadLetterRoute(
                rabbitConfig.emailVerificationQueue(),
                RabbitConfig.EMAIL_VERIFICATION_DEAD_ROUTING_KEY
        );
        assertDeadLetterRoute(
                rabbitConfig.emailGreetingQueue(),
                RabbitConfig.EMAIL_GREETING_DEAD_ROUTING_KEY
        );
        assertDeadLetterRoute(
                rabbitConfig.leafStatsQueue(),
                RabbitConfig.LEAF_STATS_DEAD_ROUTING_KEY
        );

        assertThat(rabbitConfig.emailVerificationDeadLetterQueue().getName())
                .isEqualTo(RabbitConfig.EMAIL_VERIFICATION_DLQ);
        assertThat(rabbitConfig.emailGreetingDeadLetterQueue().getName())
                .isEqualTo(RabbitConfig.EMAIL_GREETING_DLQ);
        assertThat(rabbitConfig.leafStatsDeadLetterQueue().getName())
                .isEqualTo(RabbitConfig.LEAF_STATS_DLQ);
    }

    @Test
    void listenerRetryInterceptor_validatesBackoffConfiguration() {
        RabbitConfig rabbitConfig = new RabbitConfig();

        assertThat(rabbitConfig.rabbitListenerRetryInterceptor(
                5,
                java.time.Duration.ofSeconds(1),
                java.time.Duration.ofSeconds(30),
                2.0
        )).isNotNull();
    }

    private void assertDeadLetterRoute(Queue queue, String routingKey) {
        assertThat(queue.getArguments())
                .containsEntry(
                        "x-dead-letter-exchange",
                        RabbitConfig.DEAD_LETTER_EXCHANGE
                )
                .containsEntry("x-dead-letter-routing-key", routingKey);
    }
}
