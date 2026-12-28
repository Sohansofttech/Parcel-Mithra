package com.logistics.platform.vehicle.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Active vehicle category definition from vehicle_categories.")
public record VehicleCategoryResponse(
        UUID id,
        @Schema(example = "SCOOTER") String code,
        @Schema(example = "Scooter") String displayName,
        String description,
        @Schema(example = "25.00") BigDecimal maxPayloadKg,
        BigDecimal cargoLengthFt,
        BigDecimal cargoWidthFt,
        BigDecimal cargoHeightFt,
        short sortOrder,
        boolean isActive
) {
}
