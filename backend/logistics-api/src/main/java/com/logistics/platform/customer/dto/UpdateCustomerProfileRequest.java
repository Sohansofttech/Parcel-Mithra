package com.logistics.platform.customer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Request payload to update customer-specific business and billing details.")
public record UpdateCustomerProfileRequest(
        @Pattern(
                regexp = "^$|^(INDIVIDUAL|BUSINESS)$",
                message = "Customer type must be INDIVIDUAL or BUSINESS."
        )
        @Schema(example = "BUSINESS", allowableValues = {"INDIVIDUAL", "BUSINESS"}, description = "Optional; existing customerType is preserved if omitted.")
        String customerType,

        @Size(max = 200, message = "Company name must not exceed 200 characters.")
        @Schema(example = "Kaveri Wholesale Traders")
        String companyName,

        @Pattern(
                regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$",
                message = "GST number must be a valid 15-character GSTIN."
        )
        @Schema(example = "29AABCK1234F1Z5", description = "Optional 15-character Indian GSTIN.")
        String gstNumber,

        @Size(max = 1000, message = "Billing address must not exceed 1000 characters.")
        @Schema(example = "42, 100 Feet Road, Indiranagar, Bengaluru 560038")
        String billingAddress,

        @NotBlank(message = "Default city is required.")
        @Size(max = 80, message = "Default city must not exceed 80 characters.")
        @Schema(example = "Bengaluru")
        String defaultCity
) {
}
