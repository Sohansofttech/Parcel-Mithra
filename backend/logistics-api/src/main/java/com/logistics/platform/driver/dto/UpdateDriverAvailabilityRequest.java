package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Request payload for {@code PUT /api/v1/drivers/availability}.
 */
public record UpdateDriverAvailabilityRequest(
        @NotBlank(message = "Availability status is required.")
        @Pattern(
                regexp = "^(OFFLINE|ONLINE|ON_TRIP)$",
                message = "Availability status must be OFFLINE, ONLINE, or ON_TRIP."
        )
        String availabilityStatus
) {
}
