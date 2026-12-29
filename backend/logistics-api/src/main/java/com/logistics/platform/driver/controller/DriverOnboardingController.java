package com.logistics.platform.driver.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.driver.dto.ConfirmDocumentUploadRequest;
import com.logistics.platform.driver.dto.DocumentUploadUrlRequest;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverDocumentStatusDto;
import com.logistics.platform.driver.dto.DriverOnboardingResponse;
import com.logistics.platform.driver.dto.SubmitOnboardingRequest;
import com.logistics.platform.driver.service.DriverOnboardingService;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/drivers")
@PreAuthorize("hasAnyRole('DRIVER', 'SUPER_ADMIN')")
@Tag(name = "Driver Onboarding & KYC", description = "Driver KYC onboarding status, private signed-URL document upload, confirmation, and submission APIs")
@SecurityRequirement(name = "bearer-jwt")
public class DriverOnboardingController {

    private final DriverOnboardingService driverOnboardingService;
    private final CurrentUserService currentUserService;

    public DriverOnboardingController(
            DriverOnboardingService driverOnboardingService,
            CurrentUserService currentUserService
    ) {
        this.driverOnboardingService = driverOnboardingService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/onboarding")
    @Operation(summary = "Get driver onboarding state, compliance fields, and per-document KYC status")
    public ResponseEntity<ApiResponse<DriverOnboardingResponse>> getOnboardingStatus() {
        return ResponseEntity.ok(ApiResponse.ok(
                driverOnboardingService.getOnboardingStatus(currentUserService.requireUserId()),
                "Driver onboarding status retrieved",
                correlationId()
        ));
    }

    @PostMapping("/documents/upload-url")
    @Operation(summary = "Validate document metadata, issue a short-lived signed upload URL, and record PENDING metadata")
    public ResponseEntity<ApiResponse<DocumentUploadUrlResponse>> createDocumentUploadUrl(
            @Valid @RequestBody DocumentUploadUrlRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverOnboardingService.createDocumentUploadUrl(currentUserService.requireUserId(), request),
                "Signed upload URL created",
                correlationId()
        ));
    }

    @PostMapping("/documents/confirm")
    @Operation(summary = "Confirm client upload to signed URL and mark document in PENDING review state")
    public ResponseEntity<ApiResponse<DriverDocumentStatusDto>> confirmDocumentUpload(
            @Valid @RequestBody ConfirmDocumentUploadRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverOnboardingService.confirmDocumentUpload(currentUserService.requireUserId(), request),
                "Document upload confirmed for review",
                correlationId()
        ));
    }

    @PostMapping("/onboarding")
    @Operation(summary = "Submit driver onboarding & KYC details for operations review (always enters PENDING state)")
    public ResponseEntity<ApiResponse<DriverOnboardingResponse>> submitOnboarding(
            @Valid @RequestBody SubmitOnboardingRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverOnboardingService.submitOnboarding(currentUserService.requireUserId(), request),
                "Driver onboarding submitted for verification",
                correlationId()
        ));
    }

    private static String correlationId() {
        return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);
    }
}
