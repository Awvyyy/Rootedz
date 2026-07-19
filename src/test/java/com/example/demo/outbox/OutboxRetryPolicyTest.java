package com.example.demo.outbox;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboxRetryPolicyTest {

    @Test
    void registerFailure_usesExponentialDelayCappedAtMaximum() {
        OutboxRetryPolicy policy = policy(10);
        OutboxEvent event = event();
        LocalDateTime failedAt = LocalDateTime.of(2026, 7, 16, 12, 0);

        policy.registerFailure(event, "failure 1", failedAt);
        assertThat(event.getNextAttemptAt())
                .isEqualTo(failedAt.plusSeconds(5));

        policy.registerFailure(event, "failure 2", failedAt);
        assertThat(event.getNextAttemptAt())
                .isEqualTo(failedAt.plusSeconds(10));

        for (int attempt = 3; attempt <= 9; attempt++) {
            policy.registerFailure(event, "failure " + attempt, failedAt);
        }

        assertThat(policy.delayAfterFailure(9)).isEqualTo(Duration.ofMinutes(1));
        assertThat(event.getNextAttemptAt())
                .isEqualTo(failedAt.plusMinutes(1));
    }

    @Test
    void registerFailure_atConfiguredLimitBecomesFailed() {
        OutboxRetryPolicy policy = policy(3);
        OutboxEvent event = event();
        LocalDateTime failedAt = LocalDateTime.now();

        policy.registerFailure(event, "one", failedAt);
        policy.registerFailure(event, "two", failedAt);
        policy.registerFailure(event, "three", failedAt);

        assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(event.getAttempts()).isEqualTo(3);
        assertThat(event.getNextAttemptAt()).isNull();
    }

    @Test
    void constructor_rejectsInvalidRetryConfiguration() {
        assertThatThrownBy(() -> new OutboxRetryPolicy(
                0,
                Duration.ofSeconds(5),
                Duration.ofMinutes(1),
                2.0
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("max-attempts");

        assertThatThrownBy(() -> new OutboxRetryPolicy(
                5,
                Duration.ofMinutes(2),
                Duration.ofMinutes(1),
                2.0
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("max-delay");
    }

    private OutboxRetryPolicy policy(int maxAttempts) {
        return new OutboxRetryPolicy(
                maxAttempts,
                Duration.ofSeconds(5),
                Duration.ofMinutes(1),
                2.0
        );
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
