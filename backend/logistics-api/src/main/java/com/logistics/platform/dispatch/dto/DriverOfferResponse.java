package com.logistics.platform.dispatch.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Driver-facing view of a delivery offer in {@code public.driver_assignments}.
 */
public record DriverOfferResponse(
        UUID assignmentId,
        UUID bookingId,
        String bookingNumber,
        String assignmentStatus,
        UUID vehicleId,
        String vehicleCategory,
        BigDecimal estimatedWeightKg,
        BigDecimal estimatedDistanceKm,
        Integer estimatedDurationMin,
        BigDecimal quotedAmountInr,
        String currency,
        OfferStopSummary pickup,
        OfferStopSummary drop,
        Instant offeredAt,
        Instant expiresAt
) {
    public record OfferStopSummary(
            String addressLine,
            String landmark,
            double latitude,
            double longitude
    ) {
    }
}
