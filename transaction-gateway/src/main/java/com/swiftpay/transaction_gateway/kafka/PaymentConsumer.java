package com.swiftpay.transaction_gateway.kafka;

import com.swiftpay.transaction_gateway.config.KafkaConfig;
import com.swiftpay.transaction_gateway.dto.PaymentEvent;
import com.swiftpay.transaction_gateway.entity.Payment;
import com.swiftpay.transaction_gateway.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentConsumer {

    private final PaymentRepository paymentRepository;

    @KafkaListener(topics = KafkaConfig.PAYMENT_COMPLETED_TOPIC, groupId = "transaction-gateway-group")
    @Transactional
    public void consumePaymentCompleted(PaymentEvent event) {
        log.info("Consuming PaymentCompleted event for transactionId: {}", event.getTransactionId());
        updatePaymentStatus(event.getTransactionId(), "COMPLETED");
    }

    @KafkaListener(topics = KafkaConfig.PAYMENT_FAILED_TOPIC, groupId = "transaction-gateway-group")
    @Transactional
    public void consumePaymentFailed(PaymentEvent event) {
        log.info("Consuming PaymentFailed event for transactionId: {}. Reason: {}", event.getTransactionId(), event.getFailureReason());
        updatePaymentStatus(event.getTransactionId(), "FAILED");
    }

    private void updatePaymentStatus(String transactionId, String status) {
        paymentRepository.findById(transactionId).ifPresentOrElse(
            payment -> {
                payment.setStatus(status);
                paymentRepository.save(payment);
                log.info("Updated status of transactionId: {} to {}", transactionId, status);
            },
            () -> log.error("Payment not found for transactionId: {}", transactionId)
        );
    }
}
