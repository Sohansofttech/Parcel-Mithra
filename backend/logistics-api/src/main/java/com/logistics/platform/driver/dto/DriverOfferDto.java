package com.logistics.platform.driver.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Driver job offer view mapped from {@code driver_assignments}, {@code bookings},
 * {@code booking_stops}, {@code vehicle_categories}, and {@code payments}.
 */
public record DriverOfferDto(
        UUID id,
        UUID bookingId,
        String bookingNumber,
        String status,
        String offerStatus,
        String vehicleCategory,
        String twoWheelerType,
        String city,
        String pickupArea,
        String dropArea,
        DriverOfferStopDto pickupStop,
        DriverOfferStopDto dropStop,
        List<DriverOfferStopDto> stops,
        String goodsDescription,
        BigDecimal estimatedWeightKg,
        BigDecimal estimatedDistanceKm,
        Integer estimatedDurationMin,
        BigDecimal estimatedFareInr,
        BigDecimal estimatedPayoutInr,
        String paymentMethod,
        BigDecimal collectCashInr,
        String currency,
        Instant expiresAt,
        Instant offeredAt,
        String declineReason
) {
}
