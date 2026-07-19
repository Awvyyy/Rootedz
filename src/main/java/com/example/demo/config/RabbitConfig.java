package com.example.demo.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@EnableRabbit
public class RabbitConfig {

    private static final Logger log =
            LoggerFactory.getLogger(RabbitConfig.class);

    public static final String EXCHANGE = "rooted.events";

    public static final String EMAIL_VERIFICATION_QUEUE = "rooted.email.verification";
    public static final String EMAIL_VERIFICATION_ROUTING_KEY = "email.verification";
    public static final String EMAIL_VERIFICATION_DLQ =
            "rooted.email.verification.dlq";
    public static final String EMAIL_VERIFICATION_DEAD_ROUTING_KEY =
            "email.verification.dead";

    public static final String EMAIL_GREETING_QUEUE = "rooted.email.greeting";
    public static final String EMAIL_GREETING_ROUTING_KEY = "email.greeting";
    public static final String EMAIL_GREETING_DLQ = "rooted.email.greeting.dlq";
    public static final String EMAIL_GREETING_DEAD_ROUTING_KEY =
            "email.greeting.dead";

    public static final String LEAF_STATS_QUEUE = "rooted.leaf.stats";
    public static final String LEAF_LIKED_ROUTING_KEY = "leaf.liked";
    public static final String LEAF_UNLIKED_ROUTING_KEY = "leaf.unliked";
    public static final String LEAF_STATS_DLQ = "rooted.leaf.stats.dlq";
    public static final String LEAF_STATS_DEAD_ROUTING_KEY = "leaf.stats.dead";
    public static final String DEAD_LETTER_EXCHANGE = "rooted.events.dlx";


    @Bean
    public DirectExchange rootedExchange() {
        return ExchangeBuilder
                .directExchange(EXCHANGE)
                .durable(true)
                .build();
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return ExchangeBuilder
                .directExchange(DEAD_LETTER_EXCHANGE)
                .durable(true)
                .build();
    }

    @Bean
    public Queue emailVerificationQueue() {
        return QueueBuilder
                .durable(EMAIL_VERIFICATION_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(EMAIL_VERIFICATION_DEAD_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue emailGreetingQueue() {
        return QueueBuilder
                .durable(EMAIL_GREETING_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(EMAIL_GREETING_DEAD_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue leafStatsQueue() {
        return QueueBuilder
                .durable(LEAF_STATS_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(LEAF_STATS_DEAD_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue emailVerificationDeadLetterQueue() {
        return QueueBuilder.durable(EMAIL_VERIFICATION_DLQ).build();
    }

    @Bean
    public Queue emailGreetingDeadLetterQueue() {
        return QueueBuilder.durable(EMAIL_GREETING_DLQ).build();
    }

    @Bean
    public Queue leafStatsDeadLetterQueue() {
        return QueueBuilder.durable(LEAF_STATS_DLQ).build();
    }

    @Bean
    public Binding emailVerificationBinding(
            Queue emailVerificationQueue,
            DirectExchange rootedExchange
    ) {
        return BindingBuilder
                .bind(emailVerificationQueue)
                .to(rootedExchange)
                .with(EMAIL_VERIFICATION_ROUTING_KEY);
    }

    @Bean
    public Binding emailGreetingBinding(
            Queue emailGreetingQueue,
            DirectExchange rootedExchange
    ) {
        return BindingBuilder
                .bind(emailGreetingQueue)
                .to(rootedExchange)
                .with(EMAIL_GREETING_ROUTING_KEY);
    }

    @Bean
    public Binding leafLikedBinding(
            Queue leafStatsQueue,
            DirectExchange rootedExchange
    ) {
        return BindingBuilder
                .bind(leafStatsQueue)
                .to(rootedExchange)
                .with(LEAF_LIKED_ROUTING_KEY);
    }

    @Bean
    public Binding leafUnlikedBinding(
            Queue leafStatsQueue,
            DirectExchange rootedExchange
    ) {
        return BindingBuilder
                .bind(leafStatsQueue)
                .to(rootedExchange)
                .with(LEAF_UNLIKED_ROUTING_KEY);
    }

    @Bean
    public Binding emailVerificationDeadLetterBinding(
            Queue emailVerificationDeadLetterQueue,
            DirectExchange deadLetterExchange
    ) {
        return BindingBuilder
                .bind(emailVerificationDeadLetterQueue)
                .to(deadLetterExchange)
                .with(EMAIL_VERIFICATION_DEAD_ROUTING_KEY);
    }

    @Bean
    public Binding emailGreetingDeadLetterBinding(
            Queue emailGreetingDeadLetterQueue,
            DirectExchange deadLetterExchange
    ) {
        return BindingBuilder
                .bind(emailGreetingDeadLetterQueue)
                .to(deadLetterExchange)
                .with(EMAIL_GREETING_DEAD_ROUTING_KEY);
    }

    @Bean
    public Binding leafStatsDeadLetterBinding(
            Queue leafStatsDeadLetterQueue,
            DirectExchange deadLetterExchange
    ) {
        return BindingBuilder
                .bind(leafStatsDeadLetterQueue)
                .to(deadLetterExchange)
                .with(LEAF_STATS_DEAD_ROUTING_KEY);
    }

    @Bean
    public MessageConverter messageConverter() {
        return new JacksonJsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(
            ConnectionFactory connectionFactory,
            MessageConverter messageConverter
    ) {
        RabbitTemplate rabbitTemplate = new RabbitTemplate(connectionFactory);
        rabbitTemplate.setMessageConverter(messageConverter);
        rabbitTemplate.setMandatory(true);
        rabbitTemplate.setReturnsCallback(returned -> log.warn(
                "RabbitMQ returned unroutable message: replyCode={}, "
                        + "exchange={}, routingKey={}",
                returned.getReplyCode(),
                returned.getExchange(),
                returned.getRoutingKey()
        ));
        return rabbitTemplate;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            MessageConverter messageConverter,
            org.aopalliance.intercept.MethodInterceptor
                    rabbitListenerRetryInterceptor
    ) {
        SimpleRabbitListenerContainerFactory factory =
                new SimpleRabbitListenerContainerFactory();

        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(messageConverter);
        factory.setDefaultRequeueRejected(false);
        factory.setAdviceChain(rabbitListenerRetryInterceptor);

        return factory;
    }

    @Bean
    public org.aopalliance.intercept.MethodInterceptor
            rabbitListenerRetryInterceptor(
            @Value("${messaging.consumer.retry.max-attempts:5}")
            int maxAttempts,
            @Value("${messaging.consumer.retry.initial-delay:1s}")
            Duration initialDelay,
            @Value("${messaging.consumer.retry.max-delay:30s}")
            Duration maxDelay,
            @Value("${messaging.consumer.retry.multiplier:2.0}")
            double multiplier
    ) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException(
                    "messaging.consumer.retry.max-attempts must be at least one"
            );
        }
        if (initialDelay == null || initialDelay.isNegative()) {
            throw new IllegalArgumentException(
                    "messaging.consumer.retry.initial-delay must not be negative"
            );
        }
        if (maxDelay == null || maxDelay.compareTo(initialDelay) < 0) {
            throw new IllegalArgumentException(
                    "messaging.consumer.retry.max-delay must not be shorter "
                            + "than the initial delay"
            );
        }
        if (!Double.isFinite(multiplier) || multiplier <= 1.0) {
            throw new IllegalArgumentException(
                    "messaging.consumer.retry.multiplier must be greater than one"
            );
        }

        return RetryInterceptorBuilder.stateless()
                .maxRetries(maxAttempts - 1)
                .backOffOptions(
                        initialDelay.toMillis(),
                        multiplier,
                        maxDelay.toMillis()
                )
                .recoverer((message, cause) -> {
                    MessageProperties properties = message.getMessageProperties();
                    log.warn(
                            "Rabbit listener retries exhausted: queue={}, "
                                    + "exchange={}, routingKey={}, exceptionType={}",
                            properties.getConsumerQueue(),
                            properties.getReceivedExchange(),
                            properties.getReceivedRoutingKey(),
                            cause.getClass().getSimpleName()
                    );
                    throw new AmqpRejectAndDontRequeueException(
                            "Rabbit listener retries exhausted"
                    );
                })
                .build();
    }
}
