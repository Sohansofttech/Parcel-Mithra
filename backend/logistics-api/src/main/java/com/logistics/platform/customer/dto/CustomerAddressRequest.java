package com.logistics.platform.customer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Request payload to create or update a customer saved address.")
public record CustomerAddressRequest(
        @NotBlank(message = "Address label is required.")
        @Size(max = 60, message = "Label must not exceed 60 characters.")
        @Schema(example = "Indiranagar Warehouse")
        String label,

        @NotBlank(message = "Street address is required.")
        @Size(max = 500, message = "Address line must not exceed 500 characters.")
        @Schema(example = "42, 100 Feet Road, Indiranagar")
        String addressLine,

        @Size(max = 200, message = "Landmark must not exceed 200 characters.")
        @Schema(example = "Near CMH Road Metro Station")
        String landmark,

        @NotBlank(message = "City is required.")
        @Size(max = 80, message = "City must not exceed 80 characters.")
        @Schema(example = "Bengaluru")
        String city,

        @Size(max = 80, message = "State must not exceed 80 characters.")
        @Schema(example = "Karnataka", description = "Defaults to Karnataka when omitted.")
        String state,

        @Pattern(regexp = "^$|^[0-9]{6}$", message = "Postal code must be exactly 6 digits.")
        @Schema(example = "560038")
        String postalCode,

        @Size(max = 150, message = "Contact name must not exceed 150 characters.")
        @Schema(example = "Ananya Rao")
        String contactName,

        @Pattern(regexp = "^$|^\\+?[1-9]\\d{9,14}$", message = "Contact phone must be a valid E.164 or 10-digit number.")
        @Schema(example = "+919845012345")
        String contactPhone,

        @NotNull(message = "Latitude is required.")
        @DecimalMin(value = "-90.0", message = "Latitude must be greater than or equal to -90.0.")
        @DecimalMax(value = "90.0", message = "Latitude must be less than or equal to 90.0.")
        @Schema(example = "12.978369", requiredMode = Schema.RequiredMode.REQUIRED)
        Double latitude,

        @NotNull(message = "Longitude is required.")
        @DecimalMin(value = "-180.0", message = "Longitude must be greater than or equal to -180.0.")
        @DecimalMax(value = "180.0", message = "Longitude must be less than or equal to 180.0.")
        @Schema(example = "77.640836", requiredMode = Schema.RequiredMode.REQUIRED)
        Double longitude,

        @Size(max = 255, message = "Google Place ID must not exceed 255 characters.")
        @Schema(example = "ChIJbU60yXAWrjsR4E9-UejD3_g")
        String googlePlaceId,

        @Schema(example = "true")
        boolean isDefault
) {
}
