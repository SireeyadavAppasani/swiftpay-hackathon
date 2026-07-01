package com.swiftpay.transaction_gateway.service;

import com.swiftpay.transaction_gateway.dto.BalanceResponse;
import com.swiftpay.transaction_gateway.dto.PaymentEvent;
import com.swiftpay.transaction_gateway.dto.PaymentRequest;
import com.swiftpay.transaction_gateway.dto.PaymentResponse;
import com.swiftpay.transaction_gateway.entity.Payment;
import com.swiftpay.transaction_gateway.exception.DuplicateTransactionException;
import com.swiftpay.transaction_gateway.exception.InsufficientFundsException;
import com.swiftpay.transaction_gateway.exception.ResourceNotFoundException;
import com.swiftpay.transaction_gateway.kafka.PaymentProducer;
import com.swiftpay.transaction_gateway.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentProducer paymentProducer;
    private final RedisTemplate<String, String> redisTemplate;
    
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${ledger.service.url}")
    private String ledgerServiceUrl;

    @Transactional
    public PaymentResponse initiatePayment(PaymentRequest request) {
        log.info("Initiating payment for transactionId: {}", request.getTransactionId());

        // 1. Idempotency Check using Redis
        String idempotencyKey = "idempotency:payment:" + request.getTransactionId();
        Boolean isNew = redisTemplate.opsForValue().setIfAbsent(idempotencyKey, "PENDING", Duration.ofHours(24));
        if (isNew == null || !isNew) {
            log.warn("Duplicate transaction detected for transactionId: {}", request.getTransactionId());
            throw new DuplicateTransactionException("Transaction ID " + request.getTransactionId() + " has already been processed or is in progress.");
        }

        try {
            // 2. Validate sender balance
            BigDecimal senderBalance = getSenderBalance(request.getSenderId());
            if (senderBalance.compareTo(request.getAmount()) < 0) {
                log.warn("Insufficient funds for senderId: {}. Balance: {}, Required: {}", 
                        request.getSenderId(), senderBalance, request.getAmount());
                throw new InsufficientFundsException("Insufficient funds. Sender has " + senderBalance + " " + request.getCurrency());
            }

            // 3. Save initial request with PENDING status to DB
            Payment payment = Payment.builder()
                    .id(request.getTransactionId())
                    .senderId(request.getSenderId())
                    .receiverId(request.getReceiverId())
                    .amount(request.getAmount())
                    .currency(request.getCurrency())
                    .status("PENDING")
                    .build();

            payment = paymentRepository.save(payment);

            // 4. Emit PaymentInitiated event to Kafka
            PaymentEvent event = PaymentEvent.builder()
                    .transactionId(request.getTransactionId())
                    .senderId(request.getSenderId())
                    .receiverId(request.getReceiverId())
                    .amount(request.getAmount())
                    .currency(request.getCurrency())
                    .status("INITIATED")
                    .build();

            paymentProducer.sendPaymentInitiatedEvent(event);

            return PaymentResponse.builder()
                    .transactionId(payment.getId())
                    .senderId(payment.getSenderId())
                    .receiverId(payment.getReceiverId())
                    .amount(payment.getAmount())
                    .currency(payment.getCurrency())
                    .status(payment.getStatus())
                    .message("Payment initiated successfully and is currently pending processing.")
                    .createdAt(payment.getCreatedAt())
                    .updatedAt(payment.getUpdatedAt())
                    .build();

        } catch (Exception ex) {
            // Evict idempotency key if save/kafka/validation fails so user can retry
            redisTemplate.delete(idempotencyKey);
            log.error("Failed to initiate payment for transactionId: {}. Reason: {}", request.getTransactionId(), ex.getMessage());
            throw ex;
        }
    }

    private BigDecimal getSenderBalance(String senderId) {
        String cacheKey = "balance:" + senderId;
        String cachedBalance = redisTemplate.opsForValue().get(cacheKey);

        if (cachedBalance != null) {
            log.info("Balance cache hit for senderId: {} -> {}", senderId, cachedBalance);
            return new BigDecimal(cachedBalance);
        }

        log.info("Balance cache miss for senderId: {}. Querying Ledger Service.", senderId);
        String url = ledgerServiceUrl + "/v1/accounts/" + senderId + "/balance";
        try {
            BalanceResponse response = restTemplate.getForObject(url, BalanceResponse.class);
            if (response == null || response.getBalance() == null) {
                throw new ResourceNotFoundException("Account details not found for senderId: " + senderId);
            }
            
            // Cache balance in Redis for 10 seconds to reduce load but preserve fresh state
            redisTemplate.opsForValue().set(cacheKey, response.getBalance().toPlainString(), Duration.ofSeconds(10));
            return response.getBalance();
        } catch (HttpClientErrorException.NotFound ex) {
            log.error("Sender account not found: {}", senderId);
            throw new ResourceNotFoundException("Sender account not found: " + senderId);
        } catch (Exception ex) {
            log.error("Error calling Ledger Service to fetch balance for senderId: {}", senderId, ex);
            throw new RuntimeException("Ledger Service is currently unavailable. Please try again later.");
        }
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentStatus(String transactionId) {
        Payment payment = paymentRepository.findById(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment transaction not found for ID: " + transactionId));

        return PaymentResponse.builder()
                .transactionId(payment.getId())
                .senderId(payment.getSenderId())
                .receiverId(payment.getReceiverId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .status(payment.getStatus())
                .message("Current transaction status: " + payment.getStatus())
                .createdAt(payment.getCreatedAt())
                .updatedAt(payment.getUpdatedAt())
                .build();
    }
}
