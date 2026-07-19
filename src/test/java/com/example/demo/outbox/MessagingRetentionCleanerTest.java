package com.example.demo.outbox;

import com.example.demo.messaging.idempotency.ConsumerEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessagingRetentionCleanerTest {

    @Mock
    OutboxEventRepository outboxEventRepository;

    @Mock
    ConsumerEventRepository consumerEventRepository;

    @Test
    void cleanupExpiredEvents_deletesOnlyBoundedTerminalBatches() {
        when(outboxEventRepository.deleteSentBefore(
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.eq(500)
        )).thenReturn(12);
        when(outboxEventRepository.deleteFailedBefore(
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.eq(500)
        )).thenReturn(2);
        when(consumerEventRepository.deleteProcessedBefore(
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.eq(500)
        )).thenReturn(7);
        when(outboxEventRepository.countByStatus(OutboxStatus.FAILED))
                .thenReturn(1L);

        MessagingRetentionCleaner cleaner = cleaner(500);
        LocalDateTime before = LocalDateTime.now();

        cleaner.cleanupExpiredEvents();

        LocalDateTime after = LocalDateTime.now();
        ArgumentCaptor<LocalDateTime> sentCutoff =
                ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> failedCutoff =
                ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> consumerCutoff =
                ArgumentCaptor.forClass(LocalDateTime.class);

        verify(outboxEventRepository).deleteSentBefore(
                sentCutoff.capture(),
                org.mockito.ArgumentMatchers.eq(500)
        );
        verify(outboxEventRepository).deleteFailedBefore(
                failedCutoff.capture(),
                org.mockito.ArgumentMatchers.eq(500)
        );
        verify(consumerEventRepository).deleteProcessedBefore(
                consumerCutoff.capture(),
                org.mockito.ArgumentMatchers.eq(500)
        );

        assertThat(sentCutoff.getValue()).isBetween(
                before.minusDays(1),
                after.minusDays(1)
        );
        assertThat(failedCutoff.getValue()).isBetween(
                before.minusDays(30),
                after.minusDays(30)
        );
        assertThat(consumerCutoff.getValue()).isBetween(
                before.minusDays(7),
                after.minusDays(7)
        );
    }

    @Test
    void constructor_rejectsUnboundedOrUnsafeRetentionSettings() {
        assertThatThrownBy(() -> cleaner(10_001))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("batch-size");

        assertThatThrownBy(() -> new MessagingRetentionCleaner(
                outboxEventRepository,
                consumerEventRepository,
                Duration.ofDays(30),
                Duration.ofDays(30),
                Duration.ofDays(7),
                500
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("failed-ttl");
    }

    private MessagingRetentionCleaner cleaner(int batchSize) {
        return new MessagingRetentionCleaner(
                outboxEventRepository,
                consumerEventRepository,
                Duration.ofDays(1),
                Duration.ofDays(30),
                Duration.ofDays(7),
                batchSize
        );
    }
}
