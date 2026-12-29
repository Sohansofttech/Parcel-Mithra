package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request payload for {@code PUT /api/v1/drivers/bank-details}.
 */
public record UpdateBankDetailsRequest(
        @NotBlank(message = "Account holder name is required.")
        @Size(max = 150, message = "Account holder name cannot exceed 150 characters.")
        String accountHolderName,

        @NotBlank(message = "Bank name is required.")
        @Size(max = 120, message = "Bank name cannot exceed 120 characters.")
        String bankName,

        @NotBlank(message = "Account number is required.")
        @Pattern(
                regexp = "^([Xx*]{4,14}\\d{4}|\\d{9,18})$",
                message = "Account number must be a valid 9-18 digit or masked account number."
        )
        String accountNumberMasked,

        @NotBlank(message = "IFSC code is required.")
        @Pattern(
                regexp = "^[A-Z]{4}0[A-Z0-9]{6}$",
                message = "Enter a valid 11-character uppercase IFSC code (e.g. HDFC0001234)."
        )
        String ifscCode,

        @Size(max = 100, message = "UPI ID cannot exceed 100 characters.")
        String upiId
) {
    @AssertTrue(message = "Enter a valid UPI ID (e.g. driver@okhdfcbank).")
    public boolean isValidUpiId() {
        if (upiId == null || upiId.isBlank()) {
            return true;
        }
        return upiId.trim().matches("^[a-zA-Z0-9._-]{2,}@[a-zA-Z]{2,}$");
    }
}
