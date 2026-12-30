package com.logistics.platform.dispatch.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional reason payload when a driver declines an offered delivery.
 */
public record DeclineOfferRequest(
        @Size(max = 500, message = "Decline reason cannot exceed 500 characters.")
        String reason
) {
}
