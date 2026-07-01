package com.swiftpay.ledger_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionHistoryResponse {
    private Long id;
    private String paymentId;
    private String accountId;
    private BigDecimal amount;
    private String type; // DEBIT, CREDIT
    private LocalDateTime timestamp;
}
