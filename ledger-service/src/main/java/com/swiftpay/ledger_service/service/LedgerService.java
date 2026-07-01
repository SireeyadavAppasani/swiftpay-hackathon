package com.swiftpay.ledger_service.service;

import com.swiftpay.ledger_service.dto.BalanceResponse;
import com.swiftpay.ledger_service.dto.PaymentEvent;
import com.swiftpay.ledger_service.dto.TransactionHistoryResponse;
import com.swiftpay.ledger_service.entity.Account;
import com.swiftpay.ledger_service.entity.LedgerTransaction;
import com.swiftpay.ledger_service.kafka.LedgerProducer;
import com.swiftpay.ledger_service.repository.AccountRepository;
import com.swiftpay.ledger_service.repository.LedgerTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class LedgerService {

    private final AccountRepository accountRepository;
    private final LedgerTransactionRepository transactionRepository;
    private final LedgerProducer ledgerProducer;
    private final RedisTemplate<String, String> redisTemplate;

    @Transactional(readOnly = true)
    public BalanceResponse getBalance(String accountId) {
        log.info("Fetching balance for accountId: {}", accountId);
        
        // Try cache first
        String cacheKey = "balance:" + accountId;
        String cachedBalance = redisTemplate.opsForValue().get(cacheKey);
        if (cachedBalance != null) {
            log.info("Balance cache hit for accountId: {} -> {}", accountId, cachedBalance);
            return BalanceResponse.builder()
                    .accountId(accountId)
                    .balance(new BigDecimal(cachedBalance))
                    .currency("USD") // Default currency
                    .build();
        }

        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new RuntimeException("Account not found for ID: " + accountId));

        // Cache balance for 1 hour since we keep it synchronized on transfer
        redisTemplate.opsForValue().set(cacheKey, account.getBalance().toPlainString(), Duration.ofHours(1));

        return BalanceResponse.builder()
                .accountId(account.getId())
                .balance(account.getBalance())
                .currency(account.getCurrency())
                .build();
    }

    @Transactional(readOnly = true)
    public List<TransactionHistoryResponse> getTransactionHistory(String accountId) {
        log.info("Fetching transaction history for accountId: {}", accountId);
        
        // Verify account exists
        if (!accountRepository.existsById(accountId)) {
            throw new RuntimeException("Account not found for ID: " + accountId);
        }

        List<LedgerTransaction> transactions = transactionRepository.findByAccountIdOrderByTimestampDesc(accountId);
        return transactions.stream()
                .map(tx -> TransactionHistoryResponse.builder()
                        .id(tx.getId())
                        .paymentId(tx.getPaymentId())
                        .accountId(tx.getAccountId())
                        .amount(tx.getAmount())
                        .type(tx.getType())
                        .timestamp(tx.getTimestamp())
                        .build())
                .collect(Collectors.toList());
    }

    /**
     * Process P2P transfer atomically inside database transaction.
     * Prevents race conditions via pessimistic locking.
     */
    @Transactional
    public void processPayment(PaymentEvent event) {
        log.info("Processing payment transactionId: {} from sender: {} to receiver: {} for amount: {}",
                event.getTransactionId(), event.getSenderId(), event.getReceiverId(), event.getAmount());

        if (event.getSenderId().equals(event.getReceiverId())) {
            failPayment(event, "Sender and receiver accounts cannot be the same.");
            return;
        }

        // Ordered locking to prevent deadlocks: always lock the smaller ID first
        String firstLockId = event.getSenderId().compareTo(event.getReceiverId()) < 0 ? event.getSenderId() : event.getReceiverId();
        String secondLockId = firstLockId.equals(event.getSenderId()) ? event.getReceiverId() : event.getSenderId();

        log.debug("Acquiring locks in order: {}, then {}", firstLockId, secondLockId);
        
        Optional<Account> firstAccountOpt = accountRepository.findByIdWithLock(firstLockId);
        Optional<Account> secondAccountOpt = accountRepository.findByIdWithLock(secondLockId);

        if (firstAccountOpt.isEmpty() || secondAccountOpt.isEmpty()) {
            String missingAccount = firstAccountOpt.isEmpty() ? firstLockId : secondLockId;
            failPayment(event, "Account " + missingAccount + " not found.");
            return;
        }

        Account firstAccount = firstAccountOpt.get();
        Account secondAccount = secondAccountOpt.get();

        Account sender = firstAccount.getId().equals(event.getSenderId()) ? firstAccount : secondAccount;
        Account receiver = firstAccount.getId().equals(event.getReceiverId()) ? firstAccount : secondAccount;

        // Currency checks
        if (!sender.getCurrency().equalsIgnoreCase(event.getCurrency()) || 
            !receiver.getCurrency().equalsIgnoreCase(event.getCurrency())) {
            failPayment(event, "Currency mismatch. Expected " + event.getCurrency());
            return;
        }

        // Check sender balance
        if (sender.getBalance().compareTo(event.getAmount()) < 0) {
            failPayment(event, "Insufficient funds. Sender has balance " + sender.getBalance());
            return;
        }

        // Perform balance transfer
        sender.setBalance(sender.getBalance().subtract(event.getAmount()));
        receiver.setBalance(receiver.getBalance().add(event.getAmount()));

        accountRepository.save(sender);
        accountRepository.save(receiver);

        // Record ledger transactions (debit and credit entries)
        LedgerTransaction debitTx = LedgerTransaction.builder()
                .paymentId(event.getTransactionId())
                .accountId(sender.getId())
                .amount(event.getAmount().negate())
                .type("DEBIT")
                .build();

        LedgerTransaction creditTx = LedgerTransaction.builder()
                .paymentId(event.getTransactionId())
                .accountId(receiver.getId())
                .amount(event.getAmount())
                .type("CREDIT")
                .build();

        transactionRepository.save(debitTx);
        transactionRepository.save(creditTx);

        // Synchronize balance cache in Redis
        updateBalanceCache(sender.getId(), sender.getBalance());
        updateBalanceCache(receiver.getId(), receiver.getBalance());

        log.info("Payment transactionId: {} completed successfully.", event.getTransactionId());

        // Emit PaymentCompleted event
        event.setStatus("COMPLETED");
        ledgerProducer.sendPaymentCompletedEvent(event);
    }

    private void failPayment(PaymentEvent event, String reason) {
        log.warn("Payment transactionId: {} failed processing. Reason: {}", event.getTransactionId(), reason);
        event.setStatus("FAILED");
        event.setFailureReason(reason);
        ledgerProducer.sendPaymentFailedEvent(event);
    }

    private void updateBalanceCache(String accountId, BigDecimal balance) {
        String cacheKey = "balance:" + accountId;
        try {
            redisTemplate.opsForValue().set(cacheKey, balance.toPlainString(), Duration.ofHours(1));
            log.debug("Updated Redis balance cache for accountId: {} -> {}", accountId, balance);
        } catch (Exception ex) {
            log.error("Failed to update Redis balance cache for accountId: {}", accountId, ex);
        }
    }
}
