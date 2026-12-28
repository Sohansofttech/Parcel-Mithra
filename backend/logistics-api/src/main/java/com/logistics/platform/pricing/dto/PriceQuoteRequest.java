package com.logistics.platform.pricing.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload for calculating a two-wheeler delivery price quote.
 * Client-supplied distance, duration, fare, or customer ID are intentionally excluded.
 */
public record PriceQuoteRequest(
        @NotNull(message = "Pickup latitude is required.")
        @DecimalMin(value = "-90.0", message = "Pickup latitude must be >= -90.")
        @DecimalMax(value = "90.0", message = "Pickup latitude must be <= 90.")
        Double pickupLatitude,

        @NotNull(message = "Pickup longitude is required.")
        @DecimalMin(value = "-180.0", message = "Pickup longitude must be >= -180.")
        @DecimalMax(value = "180.0", message = "Pickup longitude must be <= 180.")
        Double pickupLongitude,

        @NotNull(message = "Drop latitude is required.")
        @DecimalMin(value = "-90.0", message = "Drop latitude must be >= -90.")
        @DecimalMax(value = "90.0", message = "Drop latitude must be <= 90.")
        Double dropLatitude,

        @NotNull(message = "Drop longitude is required.")
        @DecimalMin(value = "-180.0", message = "Drop longitude must be >= -180.")
        @DecimalMax(value = "180.0", message = "Drop longitude must be <= 180.")
        Double dropLongitude,

        @NotBlank(message = "Vehicle category is required.")
        String vehicleCategory
) {
    @AssertTrue(message = "Pickup and drop coordinates must be different.")
    public boolean isDistinctCoordinates() {
        if (pickupLatitude == null || pickupLongitude == null || dropLatitude == null || dropLongitude == null) {
            return true;
        }
        return Double.compare(pickupLatitude, dropLatitude) != 0
                || Double.compare(pickupLongitude, dropLongitude) != 0;
    }
}
