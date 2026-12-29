package com.logistics.platform.driver.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/**
 * Driver onboarding & KYC status snapshot aligned with frontend {@code driverOnboardingService.js}.
 */
public record DriverOnboardingResponse(
        String kycStatus,
        String rejectionReason,
        Instant submittedAt,
        String governmentIdType,
        String governmentIdMasked,
        String licenseNumber,
        LocalDate licenseExpiryDate,
        String licenseClass,
        String bankAccountHolder,
        String bankName,
        String bankAccountMasked,
        String bankIfscCode,
        String bankUpiId,
        Map<String, DriverDocumentStatusDto> documents
) {
}
