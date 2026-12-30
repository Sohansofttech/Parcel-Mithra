package com.logistics.platform.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record SendOtpRequest(
            @NotBlank(message = "Mobile number is required.")
            @Size(min = 10, max = 16, message = "Enter a valid mobile number.")
            String phone,
            String recaptchaToken,
            String recaptchaAction
    ) {
    }

    public record SendOtpResponse(
            UUID challengeId,
            String maskedPhone,
            Instant expiresAt,
            int resendAfterSeconds,
            String provider
    ) {
    }

    public record VerifyOtpRequest(
            @NotBlank(message = "Mobile number is required.")
            String phone,
            @NotBlank(message = "OTP is required.")
            @Pattern(regexp = "^[0-9]{6}$", message = "Enter the 6-digit OTP.")
            String otp,
            UUID challengeId,
            @NotBlank(message = "Select a portal before verifying OTP.")
            String requestedPortal,
            @Size(max = 150)
            String fullName
    ) {
    }

    public record RefreshTokenRequest(
            @NotBlank(message = "Refresh token is required.")
            String refreshToken
    ) {
    }

    public record AuthUserDto(
            UUID id,
            String fullName,
            String phone,
            String role,
            String accountStatus,
            UUID customerId,
            UUID driverId,
            String driverKycStatus,
            String driverAvailability
    ) {
    }

    public record AuthSessionResponse(
            String accessToken,
            String refreshToken,
            Instant expiresAt,
            long expiresInSeconds,
            String tokenType,
            AuthUserDto user
    ) {
    }

    public record PublicAuthConfigDto(
            boolean otpProviderConfigured,
            boolean recaptchaEnabled,
            String recaptchaSiteKey,
            boolean googleMapsConfigured,
            boolean razorpayConfigured,
            String razorpayKeyId,
            String razorpayMode,
            int otpLength,
            int otpResendCooldownSeconds
    ) {
    }
}
