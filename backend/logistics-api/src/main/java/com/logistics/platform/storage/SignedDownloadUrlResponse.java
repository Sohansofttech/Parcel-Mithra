package com.logistics.platform.storage;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "Short-lived signed download URL for a private Supabase Storage document.")
public record SignedDownloadUrlResponse(
        UUID documentId,
        @Schema(example = "driver-documents") String storageBucket,
        @Schema(example = "drivers/<driverId>/DRIVING_LICENSE_FRONT/dl.pdf") String storagePath,
        @Schema(description = "Short-lived signed download URL (never a permanent public URL).") String signedUrl,
        @Schema(example = "300") int expiresInSeconds
) {
}
