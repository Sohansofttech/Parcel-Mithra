package com.logistics.platform.vehicle.dto;

import com.logistics.platform.driver.entity.KycStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Registered commercial vehicle details.")
public record VehicleResponse(
        UUID id,
        UUID driverId,
        UUID categoryId,
        @Schema(example = "KA-01-AB-4821") String registrationNumber,
        @Schema(example = "Honda") String make,
        @Schema(example = "Activa 6G") String model,
        @Schema(example = "2023") Short manufactureYear,
        @Schema(example = "25.00") BigDecimal payloadCapacityKg,
        KycStatus complianceStatus,
        Instant complianceReviewedAt,
        UUID complianceReviewedBy,
        String complianceRejectionReason,
        boolean isAvailable,
        boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
}
