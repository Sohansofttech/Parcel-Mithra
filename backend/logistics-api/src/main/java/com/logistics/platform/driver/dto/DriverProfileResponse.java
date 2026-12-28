package com.logistics.platform.driver.dto;

import com.logistics.platform.driver.entity.DriverAvailability;
import com.logistics.platform.driver.entity.KycStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Authenticated driver partner profile combining read-only identity fields with driver_profiles.")
public record DriverProfileResponse(
        UUID id,
        UUID userId,
        @Schema(example = "Mahesh Gowda") String fullName,
        @Schema(example = "mahesh@parcelmithra.in") String email,
        @Schema(example = "+919740054321") String phone,
        @Schema(example = "ACTIVE") String accountStatus,
        @Schema(example = "KA03-20210045892") String licenseNumber,
        @Schema(example = "2029-08-14") LocalDate licenseExpiryDate,
        KycStatus kycStatus,
        DriverAvailability availabilityStatus,
        @Schema(example = "Bengaluru") String operatingCity,
        @Schema(example = "4.82") BigDecimal ratingAvg,
        @Schema(example = "148") int completedTripsCount,
        boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
}
