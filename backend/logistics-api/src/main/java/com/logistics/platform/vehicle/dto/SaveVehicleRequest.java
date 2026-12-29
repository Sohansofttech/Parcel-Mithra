package com.logistics.platform.vehicle.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Request payload for registering or updating a driver's two-wheeler vehicle.
 */
public record SaveVehicleRequest(
        String category,

        @NotBlank(message = "Two-wheeler type is required.")
        String twoWheelerType,

        @NotBlank(message = "Vehicle registration number is required.")
        @Size(max = 25, message = "Registration number cannot exceed 25 characters.")
        String registrationNumber,

        @NotBlank(message = "Vehicle make is required.")
        @Size(max = 80, message = "Vehicle make cannot exceed 80 characters.")
        String make,

        @NotBlank(message = "Vehicle model is required.")
        @Size(max = 80, message = "Vehicle model cannot exceed 80 characters.")
        String model,

        @NotNull(message = "Payload capacity (kg) is required.")
        @DecimalMin(value = "1.00", message = "Two-wheeler payload capacity must be at least 1.00 kg.")
        @DecimalMax(value = "50.00", message = "Two-wheeler payload capacity cannot exceed 50.00 kg.")
        BigDecimal payloadCapacityKg,

        @NotNull(message = "Cargo box length (ft) is required.")
        @DecimalMin(value = "0.01", message = "Cargo box length must be positive.")
        BigDecimal lengthFt,

        @NotNull(message = "Cargo box width (ft) is required.")
        @DecimalMin(value = "0.01", message = "Cargo box width must be positive.")
        BigDecimal widthFt,

        @NotNull(message = "Cargo box height (ft) is required.")
        @DecimalMin(value = "0.01", message = "Cargo box height must be positive.")
        BigDecimal heightFt,

        @NotBlank(message = "Insurance policy number is required.")
        @Size(max = 80, message = "Insurance policy number cannot exceed 80 characters.")
        String insurancePolicyNumber,

        @NotNull(message = "Insurance expiry date is required.")
        @Future(message = "Insurance expiry date must be in the future.")
        LocalDate insuranceExpiryDate,

        Boolean isActive
) {
    @AssertTrue(message = "Enter a valid Indian registration plate (e.g. KA03MN4821).")
    public boolean isValidRegistrationFormat() {
        if (registrationNumber == null || registrationNumber.isBlank()) {
            return true;
        }
        String normalized = registrationNumber.replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT).trim();
        return normalized.matches("^[A-Z]{2}[0-9]{1,2}[A-Z]{1,3}[0-9]{1,4}$");
    }
}
