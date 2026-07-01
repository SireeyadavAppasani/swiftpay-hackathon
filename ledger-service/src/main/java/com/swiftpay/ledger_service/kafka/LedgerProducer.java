package com.swiftpay.ledger_service.kafka;

import com.swiftpay.ledger_service.config.KafkaConfig;
import com.swiftpay.ledger_service.dto.PaymentEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class LedgerProducer {

    private final KafkaTemplate<String, PaymentEvent> kafkaTemplate;

    public void sendPaymentCompletedEvent(PaymentEvent event) {
        log.info("Publishing PaymentCompleted event for transactionId: {}", event.getTransactionId());
        kafkaTemplate.send(KafkaConfig.PAYMENT_COMPLETED_TOPIC, event.getTransactionId(), event);
    }

    public void sendPaymentFailedEvent(PaymentEvent event) {
        log.info("Publishing PaymentFailed event for transactionId: {}. Reason: {}", event.getTransactionId(), event.getFailureReason());
        kafkaTemplate.send(KafkaConfig.PAYMENT_FAILED_TOPIC, event.getTransactionId(), event);
    }
}
