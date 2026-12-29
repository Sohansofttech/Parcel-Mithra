package com.logistics.platform.vehicle.dto;

import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.vehicle.entity.VehicleDocumentType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Vehicle compliance document metadata stored in private Supabase Storage.")
public record VehicleDocumentResponse(
        UUID id,
        UUID vehicleId,
        VehicleDocumentType documentType,
        @Schema(example = "vehicle-documents") String storageBucket,
        @Schema(example = "vehicles/<vehicleId>/RC/rc_card.pdf") String storagePath,
        @Schema(example = "application/pdf") String mimeType,
        @Schema(example = "312000") Long fileSizeBytes,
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
