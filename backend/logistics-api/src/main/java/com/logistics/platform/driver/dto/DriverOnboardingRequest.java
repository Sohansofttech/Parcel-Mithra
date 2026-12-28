package com.logistics.platform.driver.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

@Schema(description = "Driver partner onboarding submission payload.")
public record DriverOnboardingRequest(
        @NotBlank(message = "Driving license number is required.")
        @Size(max = 40, message = "License number must not exceed 40 characters.")
        @Schema(example = "KA03-20210045892")
        String licenseNumber,

        @NotNull(message = "License expiry date is required.")
        @Future(message = "License expiry date must be in the future.")
        @Schema(example = "2029-08-14")
        LocalDate licenseExpiryDate,

        @NotBlank(message = "Operating city is required.")
        @Size(max = 80, message = "Operating city must not exceed 80 characters.")
        @Schema(example = "Bengaluru")
        String operatingCity
) {
}
