package com.logistics.platform.driver.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.driver.dto.CreateDriverDocumentRequest;
import com.logistics.platform.driver.dto.DriverDocumentResponse;
import com.logistics.platform.driver.dto.DriverOnboardingRequest;
import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.driver.dto.UpdateDriverAvailabilityRequest;
import com.logistics.platform.driver.dto.UpdateDriverProfileRequest;
import com.logistics.platform.driver.service.DriverService;
import com.logistics.platform.storage.SignedDownloadUrlResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/drivers")
@Tag(name = "Drivers", description = "Authenticated driver partner profile, onboarding, availability, and KYC documents")
@SecurityRequirement(name = "bearer-jwt")
public class DriverController {

    private final DriverService driverService;

    public DriverController(DriverService driverService) {
        this.driverService = driverService;
    }

    @GetMapping("/me")
    @Operation(summary = "Get current driver profile")
    public ResponseEntity<ApiResponse<DriverProfileResponse>> getMyProfile(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverService.getMyProfile(authentication),
                "Driver profile fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PutMapping("/me")
    @Operation(summary = "Update current driver profile")
    public ResponseEntity<ApiResponse<DriverProfileResponse>> updateMyProfile(
            Authentication authentication,
            @Valid @RequestBody UpdateDriverProfileRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverService.updateMyProfile(authentication, request),
                "Driver profile updated",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PostMapping("/onboarding")
    @Operation(summary = "Submit driver onboarding details")
    public ResponseEntity<ApiResponse<DriverProfileResponse>> submitOnboarding(
            Authentication authentication,
            @Valid @RequestBody DriverOnboardingRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverService.submitOnboarding(authentication, request),
                "Driver onboarding submitted",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PutMapping("/availability")
    @Operation(summary = "Update driver duty availability (OFFLINE / ONLINE)")
    public ResponseEntity<ApiResponse<DriverProfileResponse>> updateAvailability(
            Authentication authentication,
            @Valid @RequestBody UpdateDriverAvailabilityRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverService.updateAvailability(authentication, request),
                "Driver availability updated",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/me/documents")
    @Operation(summary = "List driver KYC documents")
    public ResponseEntity<ApiResponse<List<DriverDocumentResponse>>> getMyDocuments(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverService.getMyDocuments(authentication),
                "Driver documents fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PostMapping("/me/documents")
    @Operation(
            summary = "Register driver KYC document upload",
            description = "Creates document metadata in driver_documents (PENDING review) and returns a private signed upload URL when Supabase Storage is configured."
    )
    public ResponseEntity<ApiResponse<DriverDocumentResponse>> registerDocument(
            Authentication authentication,
            @Valid @RequestBody CreateDriverDocumentRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                driverService.registerDocument(authentication, request),
                "Driver document registered",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/me/documents/{id}/download")
    @Operation(
            summary = "Generate signed download URL for driver document",
            description = "Returns a short-lived signed download URL for a private driver document after ownership/role verification."
    )
    public ResponseEntity<ApiResponse<SignedDownloadUrlResponse>> getDocumentDownloadUrl(
            Authentication authentication,
            @PathVariable("id") UUID documentId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverService.getDocumentDownloadUrl(authentication, documentId),
                "Signed download URL generated",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }
}
