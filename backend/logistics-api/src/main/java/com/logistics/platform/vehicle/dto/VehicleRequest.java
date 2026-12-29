package com.logistics.platform.vehicle.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Request payload to register or update a vehicle.")
public record VehicleRequest(
        @NotNull(message = "Vehicle category ID is required.")
        UUID categoryId,

        @NotBlank(message = "Registration number is required.")
        @Size(max = 25, message = "Registration number must not exceed 25 characters.")
        @Schema(example = "KA-01-AB-4821")
        String registrationNumber,

        @Size(max = 80, message = "Make must not exceed 80 characters.")
        @Schema(example = "Honda")
        String make,

        @Size(max = 80, message = "Model must not exceed 80 characters.")
        @Schema(example = "Activa 6G")
        String model,

        @Min(value = 1995, message = "Manufacture year must be 1995 or later.")
        @Max(value = 2035, message = "Manufacture year must be 2035 or earlier.")
        @Schema(example = "2023")
        Short manufactureYear,

        @NotNull(message = "Payload capacity in kg is required.")
        @DecimalMin(value = "0.01", message = "Payload capacity must be greater than 0 kg.")
        @DecimalMax(value = "50.00", message = "Payload capacity must not exceed 50.00 kg.")
        @Schema(example = "25.00")
        BigDecimal payloadCapacityKg,

        @Schema(example = "false", description = "Optional availability flag on update (requires APPROVED compliance).")
        Boolean isAvailable
) {
}
