package com.swiftpay.transaction_gateway.kafka;

import com.swiftpay.transaction_gateway.config.KafkaConfig;
import com.swiftpay.transaction_gateway.dto.PaymentEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentProducer {

    private final KafkaTemplate<String, PaymentEvent> kafkaTemplate;

    public void sendPaymentInitiatedEvent(PaymentEvent event) {
        log.info("Publishing PaymentInitiated event for transactionId: {}", event.getTransactionId());
        kafkaTemplate.send(KafkaConfig.PAYMENT_INITIATED_TOPIC, event.getTransactionId(), event);
    }
}
