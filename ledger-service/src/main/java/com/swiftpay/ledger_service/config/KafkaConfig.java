package com.swiftpay.ledger_service.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {

    public static final String PAYMENT_INITIATED_TOPIC = "payment-initiated-topic";
    public static final String PAYMENT_COMPLETED_TOPIC = "payment-completed-topic";
    public static final String PAYMENT_FAILED_TOPIC = "payment-failed-topic";
    public static final String PAYMENT_INITIATED_DLQ = "payment-initiated-topic.DLQ";

    @Bean
    public NewTopic paymentCompletedTopic() {
        return TopicBuilder.name(PAYMENT_COMPLETED_TOPIC)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic paymentFailedTopic() {
        return TopicBuilder.name(PAYMENT_FAILED_TOPIC)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic paymentInitiatedDlq() {
        return TopicBuilder.name(PAYMENT_INITIATED_DLQ)
                .partitions(3)
                .replicas(1)
                .build();
    }

    /**
     * Resiliency requirement: Retry mechanism for Kafka consumers (e.g. if database is temporarily down).
     * We attempt to process 3 times with a 2-second delay.
     * If it still fails, the message is sent to a Dead Letter Queue (DLQ) topic.
     */
    @Bean
    public CommonErrorHandler errorHandler(KafkaTemplate<Object, Object> template) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(template);
        // Retry up to 3 times, with 2000ms delay between retries
        return new DefaultErrorHandler(recoverer, new FixedBackOff(2000L, 3L));
    }
}
