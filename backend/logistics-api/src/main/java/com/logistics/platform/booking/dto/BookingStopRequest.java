package com.logistics.platform.booking.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Pickup or drop stop payload for creating a delivery booking.
 */
public record BookingStopRequest(
        @NotBlank(message = "Address line is required.")
        @Size(max = 500, message = "Address line cannot exceed 500 characters.")
        String addressLine,

        @Size(max = 200, message = "Landmark cannot exceed 200 characters.")
        String landmark,

        @Size(max = 150, message = "Contact name cannot exceed 150 characters.")
        String contactName,

        @Size(max = 20, message = "Contact phone cannot exceed 20 characters.")
        String contactPhone,

        @NotNull(message = "Latitude is required.")
        @DecimalMin(value = "-90.0", message = "Latitude must be >= -90.")
        @DecimalMax(value = "90.0", message = "Latitude must be <= 90.")
        Double latitude,

        @NotNull(message = "Longitude is required.")
        @DecimalMin(value = "-180.0", message = "Longitude must be >= -180.")
        @DecimalMax(value = "180.0", message = "Longitude must be <= 180.")
        Double longitude,

        @Size(max = 255, message = "Google Place ID cannot exceed 255 characters.")
        String googlePlaceId
) {
}
