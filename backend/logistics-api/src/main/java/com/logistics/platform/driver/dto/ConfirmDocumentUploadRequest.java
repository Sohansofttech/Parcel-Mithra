package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for {@code POST /api/v1/drivers/documents/confirm}.
 */
public record ConfirmDocumentUploadRequest(
        @NotBlank(message = "Document type is required.")
        String documentType,

        @NotBlank(message = "Storage path is required.")
        @Size(max = 500, message = "Storage path cannot exceed 500 characters.")
        String storagePath
) {
}
