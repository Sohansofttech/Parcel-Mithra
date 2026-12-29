package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Request payload for {@code PUT /api/v1/driver/availability}.
 */
public record UpdateDriverPortalAvailabilityRequest(
        @NotBlank(message = "Availability status is required.")
        @Pattern(
                regexp = "^(OFFLINE|ONLINE|ON_TRIP)$",
                message = "Availability status must be OFFLINE, ONLINE, or ON_TRIP."
        )
        String availabilityStatus
) {
}
