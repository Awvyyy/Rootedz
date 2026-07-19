package com.example.demo.outbox;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class OutboxEventClaimer {

    private static final String EXPIRED_LEASE_ERROR =
            "Publishing lease expired before completion";

    private final OutboxEventRepository outboxEventRepository;
    private final OutboxRetryPolicy retryPolicy;
    private final Duration processingTimeout;

    public OutboxEventClaimer(
            OutboxEventRepository outboxEventRepository,
            OutboxRetryPolicy retryPolicy,
            @Value("${outbox.publisher.processing-timeout:60s}")
            Duration processingTimeout
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.retryPolicy = retryPolicy;
        this.processingTimeout = requirePositive(
                processingTimeout,
                "outbox.publisher.processing-timeout"
        );
    }

    @Transactional
    public List<OutboxEvent> claimPendingEvents(int batchSize) {
        if (batchSize < 1) {
            throw new IllegalArgumentException(
                    "Outbox claim batch size must be at least one"
            );
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime staleBefore = now.minus(processingTimeout);

        List<OutboxEvent> events = outboxEventRepository
                .findClaimableForUpdate(now, staleBefore, batchSize);
        List<OutboxEvent> claimedEvents = new ArrayList<>(events.size());

        for (OutboxEvent event : events) {
            if (event.getStatus() == OutboxStatus.PROCESSING) {
                retryPolicy.registerFailure(event, EXPIRED_LEASE_ERROR, now);
                continue;
            }

            event.markAsProcessing();
            claimedEvents.add(event);
        }

        return claimedEvents;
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
