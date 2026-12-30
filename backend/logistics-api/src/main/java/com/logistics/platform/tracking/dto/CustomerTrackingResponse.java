package com.logistics.platform.tracking.dto;

import com.logistics.platform.tracking.dto.DriverActiveTripResponse.TripStopView;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Customer-facing live tracking view for a booking.
 * Live GPS coordinates are included only while the booking is in an active driver-assigned state.
 */
public record CustomerTrackingResponse(
        UUID bookingId,
        String bookingNumber,
        String status,
        String vehicleCategory,
        BigDecimal estimatedDistanceKm,
        Integer estimatedDurationMin,
        Instant startedAt,
        Instant completedAt,
        AssignedDriverSummary driver,
        List<TripStopView> stops,
        List<TrackingEventView> events,
        LatestLocationView latestLocation
) {
    public record AssignedDriverSummary(
            String driverName,
            BigDecimal ratingAvg,
            String vehicleRegistrationNumber,
            String vehicleMake,
            String vehicleModel
    ) {
    }

    public record TrackingEventView(
            UUID eventId,
            String eventType,
            String description,
            Double latitude,
            Double longitude,
            Instant recordedAt
    ) {
    }

    public record LatestLocationView(
            double latitude,
            double longitude,
            BigDecimal headingDeg,
            BigDecimal speedKmph,
            BigDecimal accuracyM,
            Instant recordedAt
    ) {
    }
}
