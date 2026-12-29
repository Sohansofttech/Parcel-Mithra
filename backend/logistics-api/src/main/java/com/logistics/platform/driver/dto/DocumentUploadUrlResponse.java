package com.logistics.platform.driver.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Signed upload URL and initial PENDING metadata returned by {@code POST /api/v1/drivers/documents/upload-url}.
 */
public record DocumentUploadUrlResponse(
        UUID documentId,
        String documentType,
        String type,
        String storageBucket,
        String storagePath,
        String uploadUrl,
        String token,
        int expiresInSeconds,
        String fileName,
        String mimeType,
        long sizeBytes,
        String status,
        Instant uploadedAt,
        String rejectionReason
) {
}
