package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional reason payload for {@code POST /api/v1/driver/offers/{jobId}/decline}.
 */
public record DeclineOfferRequest(
        @Size(max = 500, message = "Decline reason cannot exceed 500 characters.")
        String reason
) {
}
