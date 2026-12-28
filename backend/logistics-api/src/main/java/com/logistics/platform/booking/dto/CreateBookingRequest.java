package com.logistics.platform.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Request payload for creating a customer two-wheeler delivery booking from a saved quote.
 * Waypoints are intentionally excluded until multi-stop pricing is supported.
 */
public record CreateBookingRequest(
        @NotNull(message = "Quote ID is required.")
        UUID quoteId,

        @NotNull(message = "Pickup stop is required.")
        @Valid
        BookingStopRequest pickup,

        @NotNull(message = "Drop stop is required.")
        @Valid
        BookingStopRequest drop,

        @Size(max = 300, message = "Goods description cannot exceed 300 characters.")
        String goodsDescription,

        @DecimalMin(value = "0.01", message = "Estimated weight must be greater than 0 kg.")
        @DecimalMax(value = "50.00", message = "Estimated weight cannot exceed 50.00 kg for two-wheeler delivery.")
        BigDecimal estimatedWeightKg,

        @Future(message = "Scheduled time must be in the future.")
        Instant scheduledAt,

        @NotBlank(message = "Idempotency key is required.")
        @Size(max = 100, message = "Idempotency key cannot exceed 100 characters.")
        String idempotencyKey
) {
    @AssertTrue(message = "Pickup and drop coordinates must be different.")
    public boolean isDistinctCoordinates() {
        if (pickup == null || drop == null
                || pickup.latitude() == null || pickup.longitude() == null
                || drop.latitude() == null || drop.longitude() == null) {
            return true;
        }
        return Double.compare(pickup.latitude(), drop.latitude()) != 0
                || Double.compare(pickup.longitude(), drop.longitude()) != 0;
    }
}
