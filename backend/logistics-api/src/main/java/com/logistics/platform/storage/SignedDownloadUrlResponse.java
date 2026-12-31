package com.logistics.platform.storage;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Short-lived signed download URL and metadata for a private Supabase Storage document.")
public record SignedDownloadUrlResponse(
        UUID documentId,
        @Schema(example = "driver-documents") String storageBucket,
        @Schema(example = "drivers/<driverId>/DRIVING_LICENSE_FRONT/dl.pdf") String storagePath,
        @Schema(description = "Short-lived signed download URL (never a permanent public URL).") String signedUrl,
        @Schema(example = "300") int expiresInSeconds,
        String fileName,
        String mimeType,
        Long fileSizeBytes,
        String documentType,
        String ownerName,
        String verificationStatus,
        Instant submittedAt,
        Instant expiresAt
) {
    /** Backward-compatible 5-argument constructor used by driver/vehicle self-service endpoints. */
    public SignedDownloadUrlResponse(
            UUID documentId,
            String storageBucket,
            String storagePath,
            String signedUrl,
            int expiresInSeconds
    ) {
        this(documentId, storageBucket, storagePath, signedUrl, expiresInSeconds,
                null, null, null, null, null, null, null, null);
    }
}
