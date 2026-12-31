package com.logistics.platform.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Customer-safe tracking snapshot for a booking owned by the authenticated customer.
 * Exposes only masked driver contact, assigned vehicle summary, and the latest real
 * GPS coordinate recorded in {@code public.trip_locations}. Never fabricates coordinates.
 */
public record CustomerBookingTrackingDto(
        UUID bookingId,
        String bookingNumber,
        String status,
        String vehicleCategory,
        String agentName,
        String agentPhoneMasked,
        String vehicleRegistrationMasked,
        String pickupAddress,
        Double pickupLatitude,
        Double pickupLongitude,
        String dropAddress,
        Double dropLatitude,
        Double dropLongitude,
        Double currentLatitude,
        Double currentLongitude,
        BigDecimal speedKmph,
        Integer estimatedDurationMin,
        BigDecimal estimatedDistanceKm,
        Instant lastLocationUpdatedAt,
        boolean staleLocation,
        String trackingMode,
        int recommendedPollSeconds
) {
}
