package com.logistics.platform.auth.controller;

import com.logistics.platform.auth.dto.AuthDtos.AuthSessionResponse;
import com.logistics.platform.auth.dto.AuthDtos.PublicAuthConfigDto;
import com.logistics.platform.auth.dto.AuthDtos.RefreshTokenRequest;
import com.logistics.platform.auth.dto.AuthDtos.SendOtpRequest;
import com.logistics.platform.auth.dto.AuthDtos.SendOtpResponse;
import com.logistics.platform.auth.dto.AuthDtos.VerifyOtpRequest;
import com.logistics.platform.auth.service.AuthOtpService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Mobile Number + OTP authentication endpoints backed by Fast2SMS Smart OTP and Google reCAPTCHA v3.
 * Coexists with {@link AuthController} ({@code GET /api/v1/auth/me}) with zero duplicate mappings.
 */
@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/auth")
@Tag(name = "Mobile OTP Authentication", description = "OTP-only login (Fast2SMS Smart OTP + Google reCAPTCHA v3) and session management")
public class OtpAuthController {

    private final AuthOtpService authOtpService;
    private final CurrentUserService currentUserService;

    public OtpAuthController(AuthOtpService authOtpService, CurrentUserService currentUserService) {
        this.authOtpService = authOtpService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/config")
    @Operation(summary = "Get public non-secret authentication and integration flags")
    public ResponseEntity<ApiResponse<PublicAuthConfigDto>> getPublicConfig() {
        return ok(authOtpService.getPublicConfig(), "Public auth config retrieved");
    }

    @PostMapping("/otp/send")
    @Operation(summary = "Validate reCAPTCHA v3 token and send mobile OTP via Fast2SMS Smart OTP")
    public ResponseEntity<ApiResponse<SendOtpResponse>> sendOtp(
            @Valid @RequestBody SendOtpRequest request,
            HttpServletRequest servletRequest
    ) {
        SendOtpResponse response = authOtpService.sendOtp(
                request,
                extractClientIp(servletRequest),
                servletRequest.getHeader("User-Agent")
        );
        return ok(response, "OTP sent successfully");
    }

    @PostMapping("/otp/verify")
    @Operation(summary = "Verify mobile OTP and issue short-lived session JWT + refresh token")
    public ResponseEntity<ApiResponse<AuthSessionResponse>> verifyOtp(
            @Valid @RequestBody VerifyOtpRequest request,
            HttpServletRequest servletRequest
    ) {
        AuthSessionResponse session = authOtpService.verifyOtp(
                request,
                extractClientIp(servletRequest),
                servletRequest.getHeader("User-Agent")
        );
        return ok(session, "Authentication successful");
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token and issue a fresh short-lived access JWT")
    public ResponseEntity<ApiResponse<AuthSessionResponse>> refresh(
            @Valid @RequestBody RefreshTokenRequest request,
            HttpServletRequest servletRequest
    ) {
        AuthSessionResponse session = authOtpService.refresh(
                request.refreshToken(),
                extractClientIp(servletRequest),
                servletRequest.getHeader("User-Agent")
        );
        return ok(session, "Session refreshed");
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke current session token")
    public ResponseEntity<ApiResponse<Void>> logout() {
        UUID userId = currentUserService.requireUserId();
        UUID sessionId = extractSessionId();
        authOtpService.logout(userId, sessionId);
        return ok(null, "Signed out successfully");
    }

    private static String extractClientIp(HttpServletRequest request) {
        // Rely on request.getRemoteAddr() with server.forward-headers-strategy=framework
        // so clients cannot spoof X-Forwarded-For to bypass IP rate limiting.
        return request.getRemoteAddr();
    }

    private static UUID extractSessionId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            String sid = jwt.getClaimAsString("sid");
            if (sid != null && !sid.isBlank()) {
                try {
                    return UUID.fromString(sid);
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private <T> ResponseEntity<ApiResponse<T>> ok(T data, String message) {
        return ResponseEntity.ok(ApiResponse.ok(data, message, MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)));
    }
}
