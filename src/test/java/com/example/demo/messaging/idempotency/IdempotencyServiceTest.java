package com.example.demo.messaging.idempotency;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    @Mock
    ConsumerEventRepository consumerEventRepository;

    @Test
    void tryStartProcessing_newEventUsesAtomicInsert() {
        UUID eventId = UUID.randomUUID();
        when(consumerEventRepository.findForUpdate(eventId, "email-consumer"))
                .thenReturn(Optional.empty());
        when(consumerEventRepository.insertProcessingIfAbsent(
                eventId,
                "email-consumer"
        )).thenReturn(1);

        assertThat(service().tryStartProcessing(eventId, "email-consumer"))
                .isTrue();
    }

    @Test
    void tryStartProcessing_exhaustedEventThrowsInsteadOfSilentAck() {
        UUID eventId = UUID.randomUUID();
        ConsumerEvent event = event(eventId);
        ReflectionTestUtils.setField(event, "status", ConsumerEventStatus.FAILED);
        ReflectionTestUtils.setField(event, "attempts", 5);
        when(consumerEventRepository.findForUpdate(eventId, "email-consumer"))
                .thenReturn(Optional.of(event));

        IdempotencyService service = service();

        assertThatThrownBy(() -> service.tryStartProcessing(
                eventId,
                "email-consumer"
        )).isInstanceOf(ConsumerRetriesExhaustedException.class)
                .hasMessageContaining("email-consumer");
    }

    @Test
    void tryStartProcessing_processedDuplicateReturnsFalse() {
        UUID eventId = UUID.randomUUID();
        ConsumerEvent event = event(eventId);
        event.markAsProcessed();
        when(consumerEventRepository.findForUpdate(eventId, "email-consumer"))
                .thenReturn(Optional.of(event));

        assertThat(service().tryStartProcessing(eventId, "email-consumer"))
                .isFalse();
    }

    @Test
    void tryStartProcessing_failedRetryIncrementsAttempt() {
        UUID eventId = UUID.randomUUID();
        ConsumerEvent event = event(eventId);
        event.markAsFailed("safe error");
        when(consumerEventRepository.findForUpdate(eventId, "email-consumer"))
                .thenReturn(Optional.of(event));

        assertThat(service().tryStartProcessing(eventId, "email-consumer"))
                .isTrue();
        assertThat(event.getStatus()).isEqualTo(ConsumerEventStatus.PROCESSING);
        assertThat(event.getAttempts()).isEqualTo(2);
    }

    @Test
    void markFailed_doesNotPersistExceptionMessage() {
        UUID eventId = UUID.randomUUID();
        ConsumerEvent event = event(eventId);
        when(consumerEventRepository.findForUpdate(eventId, "email-consumer"))
                .thenReturn(Optional.of(event));

        service().markFailed(
                eventId,
                "email-consumer",
                new RuntimeException("recipient and secret token")
        );

        assertThat(event.getLastError())
                .isEqualTo("Consumer processing failed: RuntimeException")
                .doesNotContain("recipient", "secret");
    }

    @Test
    void constructor_rejectsInvalidAttemptLimit() {
        assertThatThrownBy(() -> new IdempotencyService(
                consumerEventRepository,
                0
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("max-attempts");
    }

    private IdempotencyService service() {
        return new IdempotencyService(consumerEventRepository, 5);
    }

    private ConsumerEvent event(UUID eventId) {
        return new ConsumerEvent(eventId, "email-consumer");
    }
}
