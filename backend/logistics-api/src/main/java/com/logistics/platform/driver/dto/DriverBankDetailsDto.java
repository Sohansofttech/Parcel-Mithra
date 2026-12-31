package com.logistics.platform.driver.dto;

/**
 * Driver payout bank account details returned as part of the driver profile.
 */
public record DriverBankDetailsDto(
        String accountHolderName,
        String bankName,
        String accountNumberMasked,
        String ifscCode,
        String upiId,
        String verificationStatus,
        String rejectionReason,
        java.time.Instant reviewedAt
) {
}
