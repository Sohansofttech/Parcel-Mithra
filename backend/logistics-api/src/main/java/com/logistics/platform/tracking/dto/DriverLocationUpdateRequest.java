package com.logistics.platform.tracking.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * Driver GPS telemetry payload for an active trip.
 */
public record DriverLocationUpdateRequest(
        @NotNull(message = "Latitude is required.")
        @DecimalMin(value = "-90.0", message = "Latitude must be >= -90.")
        @DecimalMax(value = "90.0", message = "Latitude must be <= 90.")
        Double latitude,

        @NotNull(message = "Longitude is required.")
        @DecimalMin(value = "-180.0", message = "Longitude must be >= -180.")
        @DecimalMax(value = "180.0", message = "Longitude must be <= 180.")
        Double longitude,

        @DecimalMin(value = "0.0", message = "Heading must be >= 0.")
        @DecimalMax(value = "360.0", message = "Heading must be <= 360.")
        BigDecimal headingDeg,

        @DecimalMin(value = "0.0", message = "Speed must be >= 0.")
        BigDecimal speedKmph,

        @DecimalMin(value = "0.0", message = "Accuracy must be >= 0.")
        BigDecimal accuracyM
) {
}
