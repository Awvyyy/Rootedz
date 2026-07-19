package com.example.demo.messaging.idempotency;

public class ConsumerRetriesExhaustedException extends RuntimeException {

    public ConsumerRetriesExhaustedException(String consumerName) {
        super("Consumer retries exhausted for " + consumerName);
    }
}
