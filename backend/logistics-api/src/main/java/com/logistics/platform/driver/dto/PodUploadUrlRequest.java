package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload for {@code POST /api/v1/driver/trips/{tripId}/pod/upload-url}.
 */
public record PodUploadUrlRequest(
        @NotBlank(message = "POD artifact type is required.")
        String artifactType,

        @NotBlank(message = "File name is required.")
        @Size(max = 255, message = "File name cannot exceed 255 characters.")
        String fileName,

        @NotBlank(message = "MIME type is required.")
        String mimeType,

        @NotNull(message = "File size in bytes is required.")
        @Min(value = 1, message = "File size must be at least 1 byte.")
        @Max(value = DriverDocumentSpec.MAX_SIZE_BYTES, message = "File size must be 5 MB or smaller.")
        Long sizeBytes
) {
}
