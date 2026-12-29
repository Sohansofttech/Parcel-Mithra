package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for {@code POST /api/v1/driver/trips/{tripId}/transition}.
 */
public record TripTransitionRequest(
        @NotBlank(message = "nextStatus is required.")
        String nextStatus,

        @Size(max = 12, message = "Pickup code cannot exceed 12 characters.")
        String pickupCode,

        @Size(max = 500, message = "Reason cannot exceed 500 characters.")
        String reason,

        @DecimalMin(value = "-90.0", message = "Latitude must be >= -90.")
        @DecimalMax(value = "90.0", message = "Latitude must be <= 90.")
        Double latitude,

        @DecimalMin(value = "-180.0", message = "Longitude must be >= -180.")
        @DecimalMax(value = "180.0", message = "Longitude must be <= 180.")
        Double longitude
) {
}
