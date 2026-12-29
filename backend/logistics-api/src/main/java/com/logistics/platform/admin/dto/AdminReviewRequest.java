package com.logistics.platform.admin.dto;

import com.logistics.platform.driver.entity.KycStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Admin KYC or compliance review decision (APPROVED or REJECTED).")
public record AdminReviewRequest(
        @NotNull(message = "Review decision status is required.")
        @Schema(example = "APPROVED", allowableValues = {"APPROVED", "REJECTED"})
        KycStatus status,

        @Size(max = 1000, message = "Reason must not exceed 1000 characters.")
        @Schema(example = "All submitted documents verified cleanly.", description = "Required (min 5 characters) when status is REJECTED.")
        String reason
) {
}
