package com.example.demo.outbox;

import com.example.demo.messaging.idempotency.ConsumerEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;

@Component
public class    MessagingRetentionCleaner {

    private static final Logger log =
            LoggerFactory.getLogger(MessagingRetentionCleaner.class);
    private static final int MAX_BATCH_SIZE = 10_000;

    private final OutboxEventRepository outboxEventRepository;
    private final ConsumerEventRepository consumerEventRepository;
    private final Duration sentTtl;
    private final Duration failedTtl;
    private final Duration processedConsumerTtl;
    private final int batchSize;

    public MessagingRetentionCleaner(
            OutboxEventRepository outboxEventRepository,
            ConsumerEventRepository consumerEventRepository,
            @Value("${outbox.retention.sent-ttl:24h}")
            Duration sentTtl,
            @Value("${outbox.retention.failed-ttl:30d}")
            Duration failedTtl,
            @Value("${outbox.retention.processed-consumer-ttl:7d}")
            Duration processedConsumerTtl,
            @Value("${outbox.retention.batch-size:500}")
            int batchSize
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.consumerEventRepository = consumerEventRepository;
        this.sentTtl = requirePositive(
                sentTtl,
                "outbox.retention.sent-ttl"
        );
        this.failedTtl = requirePositive(
                failedTtl,
                "outbox.retention.failed-ttl"
        );
        this.processedConsumerTtl = requirePositive(
                processedConsumerTtl,
                "outbox.retention.processed-consumer-ttl"
        );

        if (this.failedTtl.compareTo(this.sentTtl) <= 0) {
            throw new IllegalArgumentException(
                    "outbox.retention.failed-ttl must be longer than "
                            + "outbox.retention.sent-ttl"
            );
        }
        if (batchSize < 1 || batchSize > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException(
                    "outbox.retention.batch-size must be between 1 and "
                            + MAX_BATCH_SIZE
            );
        }

        this.batchSize = batchSize;
    }

    @Scheduled(
            initialDelayString = "${outbox.retention.initial-delay-ms:60000}",
            fixedDelayString = "${outbox.retention.cleanup-delay-ms:3600000}"
    )
    @Transactional
    public void cleanupExpiredEvents() {
        LocalDateTime now = LocalDateTime.now();
        int deletedSent = outboxEventRepository.deleteSentBefore(
                now.minus(sentTtl),
                batchSize
        );
        int deletedFailed = outboxEventRepository.deleteFailedBefore(
                now.minus(failedTtl),
                batchSize
        );
        int deletedProcessed = consumerEventRepository.deleteProcessedBefore(
                now.minus(processedConsumerTtl),
                batchSize
        );

        if (deletedSent + deletedFailed + deletedProcessed > 0) {
            log.info(
                    "Messaging retention removed sentOutbox={}, "
                            + "failedOutbox={}, processedConsumerEvents={}",
                    deletedSent,
                    deletedFailed,
                    deletedProcessed
            );
        }

        long failedEvents =
                outboxEventRepository.countByStatus(OutboxStatus.FAILED);
        if (failedEvents > 0) {
            log.warn(
                    "Outbox contains {} exhausted events requiring operator "
                            + "review or requeue",
                    failedEvents
            );
        }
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
