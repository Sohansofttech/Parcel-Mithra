package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Request payload for {@code POST /api/v1/drivers/onboarding}.
 */
public record SubmitOnboardingRequest(
        @NotBlank(message = "Government ID type is required.")
        @Pattern(
                regexp = "^(AADHAAR|PAN|VOTER_ID)$",
                message = "Government ID type must be AADHAAR, PAN, or VOTER_ID."
        )
        String governmentIdType,

        @NotBlank(message = "Government ID value is required.")
        @Size(max = 40, message = "Government ID cannot exceed 40 characters.")
        String governmentIdMasked,

        @NotBlank(message = "Driving licence number is required.")
        @Pattern(
                regexp = "^[A-Z]{2}\\d{2}[A-Z0-9]{9,13}$",
                message = "Enter a valid Indian Driving Licence number (e.g. KA0320210045812)."
        )
        String licenseNumber,

        @NotNull(message = "Driving licence expiry date is required.")
        @Future(message = "Driving licence expiry date must be in the future.")
        LocalDate licenseExpiryDate,

        @NotBlank(message = "Driving licence class is required.")
        @Pattern(
                regexp = "^(MCWG|MCWOG)$",
                message = "Licence class must be MCWG or MCWOG."
        )
        String licenseClass,

        @NotBlank(message = "Account holder name is required.")
        @Size(max = 150, message = "Account holder name cannot exceed 150 characters.")
        String bankAccountHolder,

        @NotBlank(message = "Bank name is required.")
        @Size(max = 120, message = "Bank name cannot exceed 120 characters.")
        String bankName,

        @NotBlank(message = "Bank account number is required.")
        @Pattern(
                regexp = "^([Xx*]{4,14}\\d{4}|\\d{9,18})$",
                message = "Bank account must be a valid 9-18 digit or masked account number."
        )
        String bankAccountMasked,

        @NotBlank(message = "IFSC code is required.")
        @Pattern(
                regexp = "^[A-Z]{4}0[A-Z0-9]{6}$",
                message = "Enter a valid 11-character uppercase IFSC code (e.g. HDFC0001234)."
        )
        String bankIfscCode,

        @Size(max = 100, message = "UPI ID cannot exceed 100 characters.")
        String bankUpiId,

        @AssertTrue(message = "Compliance declaration must be accepted before submitting.")
        boolean declarationAccepted
) {
    @AssertTrue(message = "Enter a valid Aadhaar (12 digits or XXXX-XXXX-1234), PAN, or Voter ID.")
    public boolean isValidGovernmentIdValue() {
        if (governmentIdType == null || governmentIdMasked == null || governmentIdMasked.isBlank()) {
            return true;
        }
        String compact = governmentIdMasked.trim().replaceAll("\\s+", "");
        return switch (governmentIdType.trim()) {
            case "AADHAAR" -> compact.matches("^(\\d{12}|[Xx*]{4}-?[Xx*]{4}-?\\d{4})$");
            case "PAN" -> compact.toUpperCase().matches("^([A-Z]{5}\\d{4}[A-Z]|X{5}\\d{4}[A-Z])$");
            case "VOTER_ID" -> compact.toUpperCase().matches("^[A-Z]{3}\\d{7}$");
            default -> true;
        };
    }

    @AssertTrue(message = "Enter a valid UPI ID (e.g. driver@okhdfcbank).")
    public boolean isValidBankUpiId() {
        if (bankUpiId == null || bankUpiId.isBlank()) {
            return true;
        }
        return bankUpiId.trim().matches("^[a-zA-Z0-9._-]{2,}@[a-zA-Z]{2,}$");
    }
}
