package com.swiftpay.ledger_service.kafka;

import com.swiftpay.ledger_service.config.KafkaConfig;
import com.swiftpay.ledger_service.dto.PaymentEvent;
import com.swiftpay.ledger_service.service.LedgerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class LedgerConsumer {

    private final LedgerService ledgerService;

    @KafkaListener(topics = KafkaConfig.PAYMENT_INITIATED_TOPIC, groupId = "ledger-service-group")
    public void consumePaymentInitiated(PaymentEvent event) {
        log.info("Consuming PaymentInitiated event for transactionId: {}", event.getTransactionId());
        try {
            ledgerService.processPayment(event);
        } catch (Exception ex) {
            log.error("Fatal error processing payment transactionId: {}. Retrying...", event.getTransactionId(), ex);
            // Re-throw exception so Kafka retry mechanism takes effect
            throw ex;
        }
    }
}
