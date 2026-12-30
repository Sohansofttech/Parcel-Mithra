package com.logistics.platform.tracking.dto;

import com.logistics.platform.common.constants.BookingStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Driver request to transition an active trip to the next lifecycle stage.
 */
public record TripTransitionRequest(
        @NotBlank(message = "Next status is required.")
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
    public TripTransitionRequest(
            BookingStatus nextStatus,
            String reason,
            Double latitude,
            Double longitude
    ) {
        this(nextStatus != null ? nextStatus.name() : null, null, reason, latitude, longitude);
    }
}
