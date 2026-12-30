package com.logistics.platform.tracking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Active trip payload returned to the authenticated driver.
 */
public record DriverActiveTripResponse(
        UUID bookingId,
        String bookingNumber,
        String status,
        List<String> allowedTransitions,
        UUID vehicleId,
        String vehicleCategory,
        String goodsDescription,
        BigDecimal estimatedWeightKg,
        BigDecimal estimatedDistanceKm,
        Integer estimatedDurationMin,
        BigDecimal quotedAmountInr,
        String currency,
        Instant startedAt,
        List<TripStopView> stops
) {
    public record TripStopView(
            UUID stopId,
            String stopType,
            int sequenceOrder,
            String addressLine,
            String landmark,
            double latitude,
            double longitude,
            Instant arrivedAt,
            Instant completedAt
    ) {
    }
}
