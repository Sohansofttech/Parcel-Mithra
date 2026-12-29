package com.logistics.platform.tracking.dto;

import com.logistics.platform.common.constants.BookingStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Driver request to transition an active trip to the next canonical status.
 */
public record TripTransitionRequest(
        @NotNull(message = "Next status is required.")
        BookingStatus nextStatus,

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
