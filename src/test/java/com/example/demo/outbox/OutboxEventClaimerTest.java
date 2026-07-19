package com.example.demo.outbox;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxEventClaimerTest {

    @Mock
    OutboxEventRepository outboxEventRepository;

    private final OutboxRetryPolicy retryPolicy = new OutboxRetryPolicy(
            5,
            Duration.ofSeconds(5),
            Duration.ofMinutes(1),
            2.0
    );

    @Test
    void claimPendingEvents_claimsPendingAndRecoversExpiredLease() {
        OutboxEvent pending = event();
        OutboxEvent expired = event();
        expired.markAsProcessing();

        when(outboxEventRepository.findClaimableForUpdate(
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.eq(20)
        )).thenReturn(List.of(pending, expired));

        LocalDateTime before = LocalDateTime.now().minusSeconds(61);
        OutboxEventClaimer claimer = new OutboxEventClaimer(
                outboxEventRepository,
                retryPolicy,
                Duration.ofSeconds(60)
        );

        List<OutboxEvent> claimed = claimer.claimPendingEvents(20);
        LocalDateTime after = LocalDateTime.now().minusSeconds(59);

        ArgumentCaptor<LocalDateTime> cutoff =
                ArgumentCaptor.forClass(LocalDateTime.class);
        verify(outboxEventRepository).findClaimableForUpdate(
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                cutoff.capture(),
                org.mockito.ArgumentMatchers.eq(20)
        );

        assertThat(cutoff.getValue()).isBetween(before, after);
        assertThat(claimed).containsExactly(pending);
        assertThat(pending.getStatus()).isEqualTo(OutboxStatus.PROCESSING);
        assertThat(pending.getAttempts()).isZero();
        assertThat(expired.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(expired.getAttempts()).isEqualTo(1);
        assertThat(expired.getNextAttemptAt()).isAfter(LocalDateTime.now());
    }

    @Test
    void claimPendingEvents_expiredLeaseAtRetryLimitBecomesFailed() {
        OutboxEvent expired = event();
        expired.markAsProcessing();
        ReflectionTestUtils.setField(expired, "attempts", 4);

        when(outboxEventRepository.findClaimableForUpdate(
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.eq(20)
        )).thenReturn(List.of(expired));

        OutboxEventClaimer claimer = new OutboxEventClaimer(
                outboxEventRepository,
                retryPolicy,
                Duration.ofSeconds(60)
        );

        List<OutboxEvent> claimed = claimer.claimPendingEvents(20);

        assertThat(claimed).isEmpty();
        assertThat(expired.getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(expired.getAttempts()).isEqualTo(5);
        assertThat(expired.getProcessingAt()).isNull();
    }

    @Test
    void constructor_rejectsNonPositiveProcessingTimeout() {
        assertThatThrownBy(() -> new OutboxEventClaimer(
                outboxEventRepository,
                retryPolicy,
                Duration.ZERO
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("processing-timeout");
    }

    @Test
    void claimPendingEvents_rejectsEmptyBatch() {
        OutboxEventClaimer claimer = new OutboxEventClaimer(
                outboxEventRepository,
                retryPolicy,
                Duration.ofSeconds(60)
        );

        assertThatThrownBy(() -> claimer.claimPendingEvents(0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("batch size");
    }

    private OutboxEvent event() {
        return new OutboxEvent(
                OutboxEventService.EMAIL_VERIFICATION_REQUESTED,
                "rooted.exchange",
                "email.verification",
                "{}"
        );
    }
}
