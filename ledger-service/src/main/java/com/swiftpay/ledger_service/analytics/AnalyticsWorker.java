package com.swiftpay.ledger_service.analytics;

import com.swiftpay.ledger_service.config.KafkaConfig;
import com.swiftpay.ledger_service.dto.PaymentEvent;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequiredArgsConstructor
@Tag(name = "Analytics Worker", description = "Endpoints and handlers for real-time payment volume analytics (Service C)")
public class AnalyticsWorker {

    private final AnalyticsRepository analyticsRepository;

    /**
     * Consume PaymentCompleted events and write to mock analytics table for real-time monitoring.
     */
    @KafkaListener(topics = KafkaConfig.PAYMENT_COMPLETED_TOPIC, groupId = "analytics-worker-group")
    public void consumePaymentCompleted(PaymentEvent event) {
        log.info("Analytics Worker: Consuming PaymentCompleted event for transactionId: {}", event.getTransactionId());
        try {
            AnalyticsPaymentVolume record = AnalyticsPaymentVolume.builder()
                    .paymentId(event.getTransactionId())
                    .amount(event.getAmount())
                    .currency(event.getCurrency())
                    .build();
            analyticsRepository.save(record);
            log.info("Analytics Worker: Saved analytics record for transactionId: {}", event.getTransactionId());
        } catch (Exception ex) {
            log.warn("Analytics Worker: Could not save analytics record (might be duplicate due to retries): {}", ex.getMessage());
        }
    }

    @GetMapping("/v1/analytics/volume")
    @Operation(summary = "Get real-time payment volume metrics", description = "Returns aggregated transaction count and volume metrics grouped by currency.")
    public ResponseEntity<Map<String, Object>> getRealTimeVolumeMetrics() {
        log.info("REST request to fetch real-time volume metrics");
        
        long totalCount = analyticsRepository.count();
        BigDecimal totalVolume = analyticsRepository.getTotalVolume();
        List<Map<String, Object>> currencyStats = analyticsRepository.getVolumeGroupedByCurrency();

        Map<String, Object> metrics = new HashMap<>();
        metrics.put("totalCount", totalCount);
        metrics.put("totalVolume", totalVolume);
        metrics.put("currencyBreakdown", currencyStats);
        metrics.put("timestamp", java.time.LocalDateTime.now());
        
        return ResponseEntity.ok(metrics);
    }
}
