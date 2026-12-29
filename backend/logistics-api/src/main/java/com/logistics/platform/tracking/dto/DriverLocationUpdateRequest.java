package com.logistics.platform.tracking.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Telemetry request and acknowledgement DTOs for {@code POST /api/v1/tracking/driver-location}.
 */
public record DriverLocationUpdateRequest(
        @NotNull(message = "Booking ID is required.")
        UUID bookingId,

        @NotNull(message = "Latitude is required.")
        @DecimalMin(value = "-90.0", message = "Latitude must be >= -90.")
        @DecimalMax(value = "90.0", message = "Latitude must be <= 90.")
        Double latitude,

        @NotNull(message = "Longitude is required.")
        @DecimalMin(value = "-180.0", message = "Longitude must be >= -180.")
        @DecimalMax(value = "180.0", message = "Longitude must be <= 180.")
        Double longitude,

        @DecimalMin(value = "0.0", message = "Heading must be between 0 and 360 degrees.")
        @DecimalMax(value = "360.0", message = "Heading must be between 0 and 360 degrees.")
        BigDecimal headingDeg,

        @DecimalMin(value = "0.0", message = "Speed must be non-negative.")
        BigDecimal speedKmph,

        @DecimalMin(value = "0.0", message = "Accuracy must be non-negative.")
        BigDecimal accuracyM
) {
    public record DriverLocationAckDto(
            UUID id,
            UUID bookingId,
            Instant recordedAt
    ) {
    }
}
