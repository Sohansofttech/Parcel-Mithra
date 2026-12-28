package com.logistics.platform.customer.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Saved pickup/drop address belonging to the authenticated customer.")
public record CustomerAddressResponse(
        UUID id,
        UUID customerId,
        @Schema(example = "Indiranagar Warehouse") String label,
        @Schema(example = "42, 100 Feet Road, Indiranagar") String addressLine,
        @Schema(example = "Near CMH Road Metro Station") String landmark,
        @Schema(example = "Bengaluru") String city,
        @Schema(example = "Karnataka") String state,
        @Schema(example = "560038") String postalCode,
        @Schema(example = "Ananya Rao") String contactName,
        @Schema(example = "+919845012345") String contactPhone,
        @Schema(example = "12.978369") Double latitude,
        @Schema(example = "77.640836") Double longitude,
        @Schema(example = "ChIJbU60yXAWrjsR4E9-UejD3_g") String googlePlaceId,
        @Schema(example = "true") boolean isDefault,
        Instant createdAt,
        Instant updatedAt
) {
}
