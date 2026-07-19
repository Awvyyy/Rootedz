package com.example.demo.outbox;

import com.example.demo.messaging.dto.EmailVerificationMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {

    @Mock
    OutboxEventClaimer outboxEventClaimer;

    @Mock
    OutboxEventRepository outboxEventRepository;

    @Mock
    RabbitTemplate rabbitTemplate;

    @Mock
    ObjectMapper objectMapper;

    @Test
    void publishPendingEvents_whenBrokerAcksAndDoesNotReturn_marksSent()
            throws Exception {
        PublishFixture fixture = fixture();
        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);
            correlationData.getFuture().complete(
                    new CorrelationData.Confirm(true, null)
            );
            return null;
        }).when(rabbitTemplate).convertAndSend(
                eq(fixture.event().getExchangeName()),
                eq(fixture.event().getRoutingKey()),
                eq(fixture.message()),
                any(CorrelationData.class)
        );

        publisher(Duration.ofSeconds(1)).publishPendingEvents();

        verify(outboxEventRepository).save(fixture.event());
        assertThat(fixture.event().getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(fixture.event().getLastError()).isNull();
        assertThat(fixture.event().getSentAt()).isNotNull();
    }

    @Test
    void publishPendingEvents_whenBrokerNacks_registersFailure()
            throws Exception {
        PublishFixture fixture = fixture();
        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);
            correlationData.getFuture().complete(
                    new CorrelationData.Confirm(false, "broker nack")
            );
            return null;
        }).when(rabbitTemplate).convertAndSend(
                eq(fixture.event().getExchangeName()),
                eq(fixture.event().getRoutingKey()),
                eq(fixture.message()),
                any(CorrelationData.class)
        );

        publisher(Duration.ofSeconds(1)).publishPendingEvents();

        assertThat(fixture.event().getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(fixture.event().getAttempts()).isEqualTo(1);
        assertThat(fixture.event().getLastError())
                .isEqualTo("RabbitMQ rejected the published message");
        verify(outboxEventClaimer).claimPendingEvents(20);
    }

    @Test
    void publishPendingEvents_whenMessageIsReturned_registersFailure()
            throws Exception {
        PublishFixture fixture = fixture();
        ReturnedMessage returnedMessage = mock(ReturnedMessage.class);
        when(returnedMessage.getReplyCode()).thenReturn(312);
        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);
            correlationData.setReturned(returnedMessage);
            correlationData.getFuture().complete(
                    new CorrelationData.Confirm(true, null)
            );
            return null;
        }).when(rabbitTemplate).convertAndSend(
                eq(fixture.event().getExchangeName()),
                eq(fixture.event().getRoutingKey()),
                eq(fixture.message()),
                any(CorrelationData.class)
        );

        publisher(Duration.ofSeconds(1)).publishPendingEvents();

        assertThat(fixture.event().getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(fixture.event().getAttempts()).isEqualTo(1);
        assertThat(fixture.event().getLastError())
                .isEqualTo(
                        "RabbitMQ returned the published message, replyCode=312"
                );
    }

    @Test
    void publishPendingEvents_whenConfirmTimesOut_registersFailure()
            throws Exception {
        PublishFixture fixture = fixture();

        publisher(Duration.ofMillis(10)).publishPendingEvents();

        assertThat(fixture.event().getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(fixture.event().getAttempts()).isEqualTo(1);
        assertThat(fixture.event().getLastError())
                .isEqualTo("RabbitMQ publisher confirmation timed out");
    }

    @Test
    void publishPendingEvents_whenRabbitSendThrows_usesSafeFailureMessage()
            throws Exception {
        PublishFixture fixture = fixture();
        doThrow(new AmqpException("sensitive broker diagnostic"))
                .when(rabbitTemplate)
                .convertAndSend(
                        eq(fixture.event().getExchangeName()),
                        eq(fixture.event().getRoutingKey()),
                        eq(fixture.message()),
                        any(CorrelationData.class)
                );

        publisher(Duration.ofSeconds(1)).publishPendingEvents();

        assertThat(fixture.event().getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(fixture.event().getAttempts()).isEqualTo(1);
        assertThat(fixture.event().getLastError())
                .isEqualTo("RabbitMQ publish operation failed")
                .doesNotContain("sensitive");
    }

    @Test
    void constructor_rejectsNonPositiveConfirmTimeout() {
        assertThatThrownBy(() -> publisher(Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("confirm-timeout");
    }

    @Test
    void constructor_rejectsLeaseThatCannotCoverConfirmWait() {
        assertThatThrownBy(() -> new OutboxPublisher(
                outboxEventClaimer,
                outboxEventRepository,
                rabbitTemplate,
                objectMapper,
                retryPolicy(),
                Duration.ofSeconds(5),
                Duration.ofSeconds(5)
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(
                        "processing-timeout must be greater than"
                );
    }

    private PublishFixture fixture() throws Exception {
        OutboxEvent event = new OutboxEvent(
                OutboxEventService.EMAIL_VERIFICATION_REQUESTED,
                "rooted.exchange",
                "email.verification",
                "{\"email\":\"aga@example.com\",\"verificationLink\":\"token\"}"
        );
        EmailVerificationMessage message = new EmailVerificationMessage(
                UUID.randomUUID(),
                "aga@example.com",
                "token"
        );

        when(outboxEventClaimer.claimPendingEvents(20))
                .thenReturn(List.of(event));
        when(objectMapper.readValue(
                event.getPayload(),
                EmailVerificationMessage.class
        )).thenReturn(message);

        return new PublishFixture(event, message);
    }

    private OutboxPublisher publisher(Duration confirmTimeout) {
        return new OutboxPublisher(
                outboxEventClaimer,
                outboxEventRepository,
                rabbitTemplate,
                objectMapper,
                retryPolicy(),
                confirmTimeout,
                Duration.ofSeconds(60)
        );
    }

    private OutboxRetryPolicy retryPolicy() {
        return new OutboxRetryPolicy(
                100,
                Duration.ofSeconds(5),
                Duration.ofMinutes(15),
                2.0
        );
    }

    private record PublishFixture(
            OutboxEvent event,
            EmailVerificationMessage message
    ) {
    }
}
