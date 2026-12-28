package com.logistics.platform.driver.dto;

import com.logistics.platform.driver.entity.DriverAvailability;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Request payload to update driver duty availability.")
public record UpdateDriverAvailabilityRequest(
        @NotNull(message = "Availability status is required.")
        @Schema(example = "ONLINE")
        DriverAvailability availabilityStatus
) {
}
