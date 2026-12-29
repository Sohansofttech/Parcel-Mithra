package com.logistics.platform.driver.dto;

import java.math.BigDecimal;

/**
 * Aggregated earnings summary and COD cash-due status for the authenticated driver.
 */
public record DriverEarningsSummaryDto(
        String currency,
        BigDecimal grossTripPayoutsInr,
        BigDecimal platformCommissionInr,
        BigDecimal bonusesAndAdjustmentsInr,
        BigDecimal penaltiesInr,
        BigDecimal withdrawalsInr,
        BigDecimal netEarningsInr,
        BigDecimal settledInr,
        BigDecimal pendingSettlementInr,
        int entryCount,
        BigDecimal cashDueInr,
        BigDecimal cashDueLimitInr,
        boolean cashJobsBlocked
) {
}
