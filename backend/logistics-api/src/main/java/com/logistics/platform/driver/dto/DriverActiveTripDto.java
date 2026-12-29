package com.logistics.platform.driver.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Active delivery trip payload returned when accepting an offer, querying active trips,
 * or advancing trip workflow milestones.
 */
public record DriverActiveTripDto(
        UUID id,
        String bookingNumber,
        String status,
        List<String> allowedTransitions,
        String vehicleCategory,
        String twoWheelerType,
        String city,
        String goodsDescription,
        BigDecimal estimatedWeightKg,
        BigDecimal estimatedDistanceKm,
        Integer estimatedDurationMin,
        BigDecimal estimatedFareInr,
        BigDecimal driverPayoutInr,
        String paymentMethod,
        BigDecimal collectCashInr,
        String currency,
        Instant startedAt,
        Instant pickupOtpVerifiedAt,
        Map<String, Instant> stageTimestamps,
        List<DriverOfferStopDto> stops
) {
}
