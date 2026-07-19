package com.example.demo.outbox;

import com.example.demo.messaging.dto.EmailGreetingMessage;
import com.example.demo.messaging.dto.EmailVerificationMessage;
import com.example.demo.messaging.dto.LeafStatsMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class OutboxPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxPublisher.class);

    private static final int BATCH_SIZE = 20;

    private final OutboxEventClaimer outboxEventClaimer;
    private final OutboxEventRepository outboxEventRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final OutboxRetryPolicy retryPolicy;
    private final Duration confirmTimeout;

    public OutboxPublisher(
            OutboxEventClaimer outboxEventClaimer,
            OutboxEventRepository outboxEventRepository,
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper,
            OutboxRetryPolicy retryPolicy,
            @Value("${outbox.publisher.confirm-timeout:5s}")
            Duration confirmTimeout,
            @Value("${outbox.publisher.processing-timeout:60s}")
            Duration processingTimeout
    ) {
        this.outboxEventClaimer = outboxEventClaimer;
        this.outboxEventRepository = outboxEventRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.retryPolicy = retryPolicy;
        this.confirmTimeout = requirePositive(
                confirmTimeout,
                "outbox.publisher.confirm-timeout"
        );
        Duration validatedProcessingTimeout = requirePositive(
                processingTimeout,
                "outbox.publisher.processing-timeout"
        );

        if (validatedProcessingTimeout.compareTo(this.confirmTimeout) <= 0) {
            throw new IllegalArgumentException(
                    "outbox.publisher.processing-timeout must be greater than "
                            + "outbox.publisher.confirm-timeout"
            );
        }
    }

    @Scheduled(fixedDelayString = "${outbox.publisher.fixed-delay-ms:5000}")
    public void publishPendingEvents() {
        List<OutboxEvent> events =
                outboxEventClaimer.claimPendingEvents(BATCH_SIZE);

        events.forEach(this::publishEvent);

        if (!events.isEmpty()) {
            log.debug(
                    "Processed {} outbox events in this publisher run",
                    events.size()
            );
        }
    }

    private void publishEvent(OutboxEvent event) {
        try {
            Object message = deserializePayload(event);
            CorrelationData correlationData = new CorrelationData(
                    event.getId() + ":" + UUID.randomUUID()
            );

            rabbitTemplate.convertAndSend(
                    event.getExchangeName(),
                    event.getRoutingKey(),
                    message,
                    correlationData
            );

            CorrelationData.Confirm confirm = correlationData
                    .getFuture()
                    .get(confirmTimeout.toMillis(), TimeUnit.MILLISECONDS);
            ReturnedMessage returnedMessage = correlationData.getReturned();

            if (returnedMessage != null) {
                throw new PublishNotConfirmedException(
                        "RabbitMQ returned the published message, replyCode="
                                + returnedMessage.getReplyCode()
                );
            }

            if (!confirm.ack()) {
                throw new PublishNotConfirmedException(
                        "RabbitMQ rejected the published message"
                );
            }

            event.markAsSent();
            outboxEventRepository.save(event);

            log.debug(
                    "Published outbox event id={}, type={}, routingKey={}",
                    event.getId(),
                    event.getEventType(),
                    event.getRoutingKey()
            );

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            registerFailure(
                    event,
                    "Interrupted while waiting for RabbitMQ confirmation",
                    exception
            );
        } catch (Exception exception) {
            registerFailure(event, safeErrorMessage(exception), exception);
        }
    }

    private void registerFailure(
            OutboxEvent event,
            String errorMessage,
            Exception exception
    ) {
        retryPolicy.registerFailure(event, errorMessage);
        outboxEventRepository.save(event);

        log.warn(
                "Failed to publish outbox event id={}, type={}, routingKey={}, "
                        + "error={}, exceptionType={}",
                event.getId(),
                event.getEventType(),
                event.getRoutingKey(),
                errorMessage,
                exception.getClass().getSimpleName()
        );
    }

    private Object deserializePayload(OutboxEvent event)
            throws JacksonException {
        return switch (event.getEventType()) {
            case OutboxEventService.EMAIL_VERIFICATION_REQUESTED ->
                    objectMapper.readValue(
                            event.getPayload(),
                            EmailVerificationMessage.class
                    );

            case OutboxEventService.GREETING_EMAIL_REQUESTED ->
                    objectMapper.readValue(
                            event.getPayload(),
                            EmailGreetingMessage.class
                    );

            case OutboxEventService.LEAF_LIKED,
                 OutboxEventService.LEAF_UNLIKED ->
                    objectMapper.readValue(
                            event.getPayload(),
                            LeafStatsMessage.class
                    );

            default -> throw new IllegalStateException(
                    "Unsupported outbox event type: " + event.getEventType()
            );
        };
    }

    private String safeErrorMessage(Exception exception) {
        if (exception instanceof PublishNotConfirmedException) {
            return exception.getMessage();
        }
        if (exception instanceof TimeoutException) {
            return "RabbitMQ publisher confirmation timed out";
        }
        if (exception instanceof ExecutionException) {
            return "RabbitMQ publisher confirmation failed";
        }
        if (exception instanceof AmqpException) {
            return "RabbitMQ publish operation failed";
        }
        if (exception instanceof JacksonException) {
            return "Outbox payload could not be deserialized";
        }

        return "Outbox publish failed: "
                + exception.getClass().getSimpleName();
    }

    private Duration requirePositive(Duration duration, String propertyName) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(
                    propertyName + " must be greater than zero"
            );
        }

        return duration;
    }

    private static final class PublishNotConfirmedException
            extends RuntimeException {

        private PublishNotConfirmedException(String message) {
            super(message);
        }
    }
}
