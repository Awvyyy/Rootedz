package com.example.demo.outbox;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

@Component
public class OutboxRetryPolicy {

    private final int maxAttempts;
    private final Duration initialDelay;
    private final Duration maxDelay;
    private final double multiplier;

    public OutboxRetryPolicy(
            @Value("${outbox.publisher.retry.max-attempts:100}")
            int maxAttempts,
            @Value("${outbox.publisher.retry.initial-delay:5s}")
            Duration initialDelay,
            @Value("${outbox.publisher.retry.max-delay:15m}")
            Duration maxDelay,
            @Value("${outbox.publisher.retry.multiplier:2.0}")
            double multiplier
    ) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException(
                    "outbox.publisher.retry.max-attempts must be at least one"
            );
        }

        this.initialDelay = requirePositive(
                initialDelay,
                "outbox.publisher.retry.initial-delay"
        );
        this.maxDelay = requirePositive(
                maxDelay,
                "outbox.publisher.retry.max-delay"
        );

        if (this.maxDelay.compareTo(this.initialDelay) < 0) {
            throw new IllegalArgumentException(
                    "outbox.publisher.retry.max-delay must not be shorter than "
                            + "outbox.publisher.retry.initial-delay"
            );
        }
        if (!Double.isFinite(multiplier) || multiplier <= 1.0) {
            throw new IllegalArgumentException(
                    "outbox.publisher.retry.multiplier must be greater than one"
            );
        }

        this.maxAttempts = maxAttempts;
        this.multiplier = multiplier;
    }

    public void registerFailure(OutboxEvent event, String errorMessage) {
        registerFailure(event, errorMessage, LocalDateTime.now());
    }

    void registerFailure(
            OutboxEvent event,
            String errorMessage,
            LocalDateTime failedAt
    ) {
        int failedAttempts = event.getAttempts() + 1;
        LocalDateTime nextAttemptAt = failedAt.plus(
                delayAfterFailure(failedAttempts)
        );

        event.registerFailure(
                errorMessage,
                maxAttempts,
                nextAttemptAt
        );
    }

    Duration delayAfterFailure(int failedAttempts) {
        if (failedAttempts < 1) {
            throw new IllegalArgumentException(
                    "Failed attempts must be at least one"
            );
        }

        double factor = Math.pow(multiplier, failedAttempts - 1);
        double calculatedMillis = initialDelay.toMillis() * factor;
        long boundedMillis = (long) Math.min(
                maxDelay.toMillis(),
                calculatedMillis
        );

        return Duration.ofMillis(Math.max(1L, boundedMillis));
    }

    private Duration requirePositive(Duration duration, String propertyName) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(
                    propertyName + " must be greater than zero"
            );
        }

        return duration;
    }
}
