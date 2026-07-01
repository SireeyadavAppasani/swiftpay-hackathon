package com.swiftpay.ledger_service.controller;

import com.swiftpay.ledger_service.dto.BalanceResponse;
import com.swiftpay.ledger_service.dto.TransactionHistoryResponse;
import com.swiftpay.ledger_service.service.LedgerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequiredArgsConstructor
@Tag(name = "Ledger Service", description = "Endpoints for checking account balances and viewing transaction history audit logs")
public class LedgerController {

    private final LedgerService ledgerService;

    @GetMapping("/v1/accounts/{accountId}/balance")
    @Operation(summary = "Get account balance", description = "Looks up the current balance for an account, with Redis caching integration.")
    public ResponseEntity<BalanceResponse> getBalance(@PathVariable String accountId) {
        log.info("REST request to fetch balance for accountId: {}", accountId);
        try {
            BalanceResponse response = ledgerService.getBalance(accountId);
            return ResponseEntity.ok(response);
        } catch (Exception ex) {
            log.error("Account not found or error occurred: {}", accountId, ex);
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/v1/accounts/{accountId}/history")
    @Operation(summary = "Get transaction history", description = "Fetches all debit and credit transaction audit logs for a specific account.")
    public ResponseEntity<List<TransactionHistoryResponse>> getTransactionHistory(@PathVariable String accountId) {
        log.info("REST request to fetch transaction history for accountId: {}", accountId);
        try {
            List<TransactionHistoryResponse> response = ledgerService.getTransactionHistory(accountId);
            return ResponseEntity.ok(response);
        } catch (Exception ex) {
            log.error("Error fetching history for accountId: {}", accountId, ex);
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/health")
    @Operation(summary = "Service Health Check", description = "Checks the health status of the Ledger service.")
    public ResponseEntity<Map<String, String>> healthCheck() {
        Map<String, String> status = new HashMap<>();
        status.put("status", "UP");
        status.put("service", "ledger-service");
        return ResponseEntity.ok(status);
    }
}
