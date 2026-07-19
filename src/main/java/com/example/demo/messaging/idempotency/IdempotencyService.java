package com.example.demo.messaging.idempotency;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class IdempotencyService {

    private final ConsumerEventRepository consumerEventRepository;
    private final int maxAttempts;

    public IdempotencyService(
            ConsumerEventRepository consumerEventRepository,
            @Value("${messaging.consumer.retry.max-attempts:5}")
            int maxAttempts
    ) {
        this.consumerEventRepository = consumerEventRepository;
        if (maxAttempts < 1) {
            throw new IllegalArgumentException(
                    "messaging.consumer.retry.max-attempts must be at least one"
            );
        }
        this.maxAttempts = maxAttempts;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean tryStartProcessing(
            UUID eventId,
            String consumerName
    ) {
        return consumerEventRepository.findForUpdate(eventId, consumerName)
                .map(event -> handleExistingEvent(event, consumerName))
                .orElseGet(() -> createProcessingEvent(eventId, consumerName));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markProcessed(
            UUID eventId,
            String consumerName
    ) {
        ConsumerEvent event = consumerEventRepository
                .findForUpdate(eventId, consumerName)
                .orElseThrow(() -> new IllegalStateException(
                        "Consumer event not found: " + eventId
                ));

        event.markAsProcessed();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(
            UUID eventId,
            String consumerName,
            Exception exception
    ) {
        ConsumerEvent event = consumerEventRepository
                .findForUpdate(eventId, consumerName)
                .orElseThrow(() -> new IllegalStateException(
                        "Consumer event not found: " + eventId
                ));

        event.markAsFailed(safeErrorMessage(exception));
    }

    private boolean handleExistingEvent(
            ConsumerEvent event,
            String consumerName
    ) {
        if (event.isProcessed()) {
            return false;
        }

        if (!event.canRetry(maxAttempts)) {
            throw new ConsumerRetriesExhaustedException(consumerName);
        }

        event.markAsProcessing();

        return true;
    }

    private boolean createProcessingEvent(
            UUID eventId,
            String consumerName
    ) {
        return consumerEventRepository.insertProcessingIfAbsent(
                eventId,
                consumerName
        ) == 1;
    }

    private String safeErrorMessage(Exception exception) {
        return "Consumer processing failed: "
                + exception.getClass().getSimpleName();
    }
}
