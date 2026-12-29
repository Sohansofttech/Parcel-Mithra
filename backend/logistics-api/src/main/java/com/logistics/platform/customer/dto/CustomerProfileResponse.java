package com.logistics.platform.customer.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Authenticated customer profile combining read-only identity fields from profiles with customer_profiles details.")
public record CustomerProfileResponse(
        @Schema(description = "Customer profile UUID (customer_profiles.id)") UUID id,
        @Schema(description = "Authenticated Supabase Auth / profiles UUID (customer_profiles.user_id)") UUID userId,
        @Schema(example = "Ananya Rao") String fullName,
        @Schema(example = "ananya.rao@bengalurulogistics.in") String email,
        @Schema(example = "+919845012345") String phone,
        @Schema(example = "ACTIVE") String accountStatus,
        @Schema(example = "BUSINESS", allowableValues = {"INDIVIDUAL", "BUSINESS"}) String customerType,
        @Schema(example = "Kaveri Wholesale Traders") String companyName,
        @Schema(example = "29AABCK1234F1Z5") String gstNumber,
        @Schema(example = "42, 100 Feet Road, Indiranagar, Bengaluru 560038") String billingAddress,
        @Schema(example = "Bengaluru") String defaultCity,
        Instant createdAt,
        Instant updatedAt
) {
}
