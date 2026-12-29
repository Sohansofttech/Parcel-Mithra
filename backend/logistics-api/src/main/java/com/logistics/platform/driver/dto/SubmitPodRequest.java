package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;

/**
 * Request payload for {@code POST /api/v1/driver/trips/{tripId}/pod}.
 */
public record SubmitPodRequest(
        @Size(max = 150, message = "Recipient name cannot exceed 150 characters.")
        String recipientName,

        @Size(max = 100, message = "Handover reference cannot exceed 100 characters.")
        String handoverReference,

        @Size(max = 255, message = "Photo name cannot exceed 255 characters.")
        String photoName,

        @Size(max = 500, message = "Photo storage path cannot exceed 500 characters.")
        String photoStoragePath,

        String signatureDataUrl,

        @Size(max = 500, message = "Signature storage path cannot exceed 500 characters.")
        String signatureStoragePath,

        Boolean cashCollectedConfirmed
) {
    @AssertTrue(message = "Recipient name or handover reference is required for Proof of Delivery.")
    public boolean hasHandoverIdentity() {
        return (recipientName != null && !recipientName.isBlank())
                || (handoverReference != null && !handoverReference.isBlank());
    }

    @AssertTrue(message = "Provide at least a delivery photo or recipient signature.")
    public boolean hasPhotoOrSignature() {
        return (photoName != null && !photoName.isBlank())
                || (photoStoragePath != null && !photoStoragePath.isBlank())
                || (signatureDataUrl != null && !signatureDataUrl.isBlank())
                || (signatureStoragePath != null && !signatureStoragePath.isBlank());
    }
}
