package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request payload for {@code PUT /api/v1/driver/me}.
 */
public record UpdateDriverPortalProfileRequest(
        @NotBlank(message = "Full name is required.")
        @Size(min = 2, max = 150, message = "Full name must be between 2 and 150 characters.")
        @Pattern(
                regexp = "^[a-zA-Z.\\s'-]+$",
                message = "Full name can only contain letters, spaces, dots, hyphens, or apostrophes."
        )
        String fullName,

        @NotBlank(message = "Phone number is required.")
        @Pattern(
                regexp = "^\\+91[6-9]\\d{9}$",
                message = "Phone number must be in Indian E.164 format (+91XXXXXXXXXX)."
        )
        String phoneE164,

        @Size(max = 20, message = "Emergency contact cannot exceed 20 characters.")
        String emergencyContact,

        @NotBlank(message = "Operating city is required.")
        String operatingCity,

        @Size(max = 60, message = "Preferred language cannot exceed 60 characters.")
        String preferredLanguage
) {
    @AssertTrue(message = "Emergency contact must be a valid Indian +91 number and differ from primary phone.")
    public boolean isValidEmergencyContact() {
        if (emergencyContact == null || emergencyContact.isBlank()) {
            return true;
        }
        String cleanEmergency = emergencyContact.trim();
        if (!cleanEmergency.matches("^\\+91[6-9]\\d{9}$")) {
            return false;
        }
        return phoneE164 == null || !cleanEmergency.equals(phoneE164.trim());
    }

    @AssertTrue(message = "Operating city must be Bengaluru.")
    public boolean isSupportedOperatingCity() {
        if (operatingCity == null || operatingCity.isBlank()) {
            return true;
        }
        return "Bengaluru".equalsIgnoreCase(operatingCity.trim());
    }
}
