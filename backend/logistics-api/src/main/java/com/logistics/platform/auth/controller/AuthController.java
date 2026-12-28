package com.logistics.platform.auth.controller;

import com.logistics.platform.auth.dto.AuthMeResponse;
import com.logistics.platform.auth.service.AuthService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/auth")
@Tag(name = "Authentication", description = "Authenticated identity and role resolution")
@SecurityRequirement(name = "bearer-jwt")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user identity and roles")
    public ResponseEntity<ApiResponse<AuthMeResponse>> getMe(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok(
                authService.getAuthenticatedUser(authentication),
                "Authenticated user fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }
}
