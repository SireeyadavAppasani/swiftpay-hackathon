package com.swiftpay.ledger_service.analytics;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Repository
public interface AnalyticsRepository extends JpaRepository<AnalyticsPaymentVolume, Long> {

    @Query("SELECT COALESCE(SUM(a.amount), 0) FROM AnalyticsPaymentVolume a")
    BigDecimal getTotalVolume();

    @Query("SELECT a.currency as currency, COALESCE(SUM(a.amount), 0) as totalAmount, COUNT(a) as totalCount FROM AnalyticsPaymentVolume a GROUP BY a.currency")
    List<Map<String, Object>> getVolumeGroupedByCurrency();
}
