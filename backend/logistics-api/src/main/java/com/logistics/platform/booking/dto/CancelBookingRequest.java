package com.logistics.platform.booking.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional reason payload when a customer cancels a booking.
 */
public record CancelBookingRequest(
        @Size(max = 500, message = "Cancellation reason cannot exceed 500 characters.")
        String reason
) {
}
