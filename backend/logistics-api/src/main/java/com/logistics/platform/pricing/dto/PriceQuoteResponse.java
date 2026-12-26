package com.logistics.platform.pricing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Calculated and persisted two-wheeler delivery price quote response.
 * Itemized fare breakdown fields reflect the calculation performed at quote creation time.
 */
public record PriceQuoteResponse(
        UUID quoteId,
        UUID pricingRuleId,
        UUID serviceZoneId,
        String serviceZoneCode,
        String vehicleCategory,
        BigDecimal distanceKm,
        int durationMin,
        BigDecimal baseFareInr,
        BigDecimal distanceFareInr,
        BigDecimal surgeMultiplier,
        BigDecimal surgeChargeInr,
        BigDecimal taxInr,
        BigDecimal estimatedTotalInr,
        String currency,
        Instant expiresAt,
        Instant createdAt
) {
}
