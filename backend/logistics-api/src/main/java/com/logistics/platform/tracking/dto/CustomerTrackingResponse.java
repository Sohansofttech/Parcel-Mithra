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
        LatestLocationView latestLocation,
        ProofOfDeliverySummary proofOfDelivery,
        CustomerReviewSummary review
) {
    public CustomerTrackingResponse(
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
        this(
                bookingId,
                bookingNumber,
                status,
                vehicleCategory,
                estimatedDistanceKm,
                estimatedDurationMin,
                startedAt,
                completedAt,
                driver,
                stops,
                events,
                latestLocation,
                null,
                null
        );
    }

    public record AssignedDriverSummary(
            String driverName,
            String phone,
            BigDecimal ratingAvg,
            String vehicleRegistrationNumber,
            String vehicleMake,
            String vehicleModel
    ) {
        public AssignedDriverSummary(
                String driverName,
                BigDecimal ratingAvg,
                String vehicleRegistrationNumber,
                String vehicleMake,
                String vehicleModel
        ) {
            this(driverName, null, ratingAvg, vehicleRegistrationNumber, vehicleMake, vehicleModel);
        }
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

    public record ProofOfDeliverySummary(
            String recipientName,
            String handoverReference,
            boolean hasPhoto,
            boolean hasSignature,
            Instant deliveredAt
    ) {
    }

    public record CustomerReviewSummary(
            UUID id,
            int rating,
            String comment,
            Instant createdAt
    ) {
    }
}
