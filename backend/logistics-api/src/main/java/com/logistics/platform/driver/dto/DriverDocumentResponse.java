package com.logistics.platform.driver.dto;

import com.logistics.platform.driver.entity.DriverDocumentType;
import com.logistics.platform.driver.entity.KycStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Driver KYC document metadata stored in private Supabase Storage.")
public record DriverDocumentResponse(
        UUID id,
        UUID driverId,
        DriverDocumentType documentType,
        @Schema(example = "driver-documents") String storageBucket,
        @Schema(example = "drivers/<driverId>/DRIVING_LICENSE_FRONT/dl_front.pdf") String storagePath,
        @Schema(example = "application/pdf") String mimeType,
        @Schema(example = "245760") Long fileSizeBytes,
        LocalDate expiryDate,
        KycStatus verificationStatus,
        String rejectionReason,
        Instant reviewedAt,
        @Schema(description = "Short-lived signed upload URL when Supabase Storage is configured; null otherwise.")
        String signedUploadUrl,
        Instant createdAt,
        Instant updatedAt
) {
}
