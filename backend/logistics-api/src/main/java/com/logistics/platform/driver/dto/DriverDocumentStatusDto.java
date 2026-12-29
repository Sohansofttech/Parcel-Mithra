package com.logistics.platform.driver.dto;

import java.time.Instant;

/**
 * Onboarding status entry for a single compliance document slot.
 */
public record DriverDocumentStatusDto(
        String type,
        String label,
        boolean required,
        String status,
        String fileName,
        String mimeType,
        Long sizeBytes,
        String storagePath,
        Instant uploadedAt,
        String rejectionReason
) {
}
