package com.swiftpay.transaction_gateway.controller;

import com.swiftpay.transaction_gateway.dto.PaymentRequest;
import com.swiftpay.transaction_gateway.dto.PaymentResponse;
import com.swiftpay.transaction_gateway.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestController
@RequiredArgsConstructor
@Tag(name = "Payment Gateway", description = "Endpoints for initiating and querying peer-to-peer payments")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/v1/payments")
    @Operation(summary = "Initiate a peer-to-peer payment", description = "Submits a payment request. The payment will be processed asynchronously.")
    public ResponseEntity<PaymentResponse> initiatePayment(@Valid @RequestBody PaymentRequest request) {
        log.info("Received payment request for transactionId: {}", request.getTransactionId());
        PaymentResponse response = paymentService.initiatePayment(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping("/v1/payments/{transactionId}")
    @Operation(summary = "Get payment transaction status", description = "Queries the current status of an initiated payment.")
    public ResponseEntity<PaymentResponse> getPaymentStatus(@PathVariable String transactionId) {
        log.info("Querying status for transactionId: {}", transactionId);
        PaymentResponse response = paymentService.getPaymentStatus(transactionId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/health")
    @Operation(summary = "Service Health Check", description = "Checks the health status of the Transaction Gateway service.")
    public ResponseEntity<Map<String, String>> healthCheck() {
        Map<String, String> status = new HashMap<>();
        status.put("status", "UP");
        status.put("service", "transaction-gateway");
        return ResponseEntity.ok(status);
    }
}
