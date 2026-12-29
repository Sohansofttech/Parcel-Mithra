package com.logistics.platform.dispatch.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Admin request to manually assign or reassign a driver and vehicle to a booking.
 */
public record AdminAssignDriverRequest(
        @NotNull(message = "Driver ID is required.")
        UUID driverId,

        @NotNull(message = "Vehicle ID is required.")
        UUID vehicleId,

        @Size(max = 500, message = "Assignment reason cannot exceed 500 characters.")
        String reason
) {
}
