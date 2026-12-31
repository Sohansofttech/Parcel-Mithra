package com.logistics.platform.admin.controller;

import com.logistics.platform.admin.dto.AdminReviewRequest;
import com.logistics.platform.admin.service.AdminVerificationService;
import com.logistics.platform.admin.service.AdminVerificationService.DocumentFilePayload;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.driver.dto.DriverDocumentResponse;
import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.storage.SignedDownloadUrlResponse;
import com.logistics.platform.vehicle.dto.VehicleDocumentResponse;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/admin")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Admin Verification", description = "SUPER_ADMIN Driver KYC and Vehicle Compliance review workflows")
@SecurityRequirement(name = "bearer-jwt")
public class AdminVerificationController {

    private final AdminVerificationService adminVerificationService;

    public AdminVerificationController(AdminVerificationService adminVerificationService) {
        this.adminVerificationService = adminVerificationService;
    }

    @GetMapping("/drivers/pending")
    @Operation(summary = "List drivers awaiting KYC review")
    public ResponseEntity<ApiResponse<List<DriverProfileResponse>>> listPendingDrivers(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminVerificationService.listPendingDrivers(authentication),
                "Pending driver KYC profiles fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PutMapping("/drivers/{driverId}/kyc")
    @Operation(summary = "Approve or reject driver KYC")
    public ResponseEntity<ApiResponse<DriverProfileResponse>> reviewDriverKyc(
            Authentication authentication,
            @PathVariable UUID driverId,
            @Valid @RequestBody AdminReviewRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminVerificationService.reviewDriverKyc(authentication, driverId, request),
                "Driver KYC review recorded",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/drivers/{driverId}/documents")
    @Operation(summary = "List driver KYC documents for admin review")
    public ResponseEntity<ApiResponse<List<DriverDocumentResponse>>> listDriverDocuments(
            Authentication authentication,
            @PathVariable UUID driverId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminVerificationService.listDriverDocuments(authentication, driverId),
                "Driver documents fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/drivers/{driverId}/documents/{documentId}/download")
    @Operation(summary = "Create a short-lived signed preview URL and metadata for a driver KYC document")
    public ResponseEntity<ApiResponse<SignedDownloadUrlResponse>> getDriverDocumentPreview(
            Authentication authentication,
            @PathVariable UUID driverId,
            @PathVariable UUID documentId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminVerificationService.createDriverDocumentPreview(authentication, driverId, documentId),
                "Signed document preview created",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/drivers/{driverId}/documents/{documentId}/file")
    @Operation(summary = "Securely stream a driver KYC document from private storage for preview or download")
    public ResponseEntity<byte[]> streamDriverDocumentFile(
            Authentication authentication,
            @PathVariable UUID driverId,
            @PathVariable UUID documentId,
            @RequestParam(defaultValue = "false") boolean download
    ) {
        return buildFileResponse(
                adminVerificationService.downloadDriverDocumentFile(authentication, driverId, documentId),
                download
        );
    }

    @PutMapping("/drivers/{driverId}/documents/{documentId}/review")
    @Operation(summary = "Approve or reject a driver KYC document")
    public ResponseEntity<ApiResponse<DriverDocumentResponse>> reviewDriverDocument(
            Authentication authentication,
            @PathVariable UUID driverId,
            @PathVariable UUID documentId,
            @Valid @RequestBody AdminReviewRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminVerificationService.reviewDriverDocument(authentication, driverId, documentId, request),
                "Driver document review recorded",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/vehicles/pending")
    @Operation(summary = "List vehicles awaiting compliance review")
    public ResponseEntity<ApiResponse<List<VehicleResponse>>> listPendingVehicles(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminVerificationService.listPendingVehicles(authentication),
                "Pending vehicles fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PutMapping("/vehicles/{vehicleId}/compliance")
    @Operation(summary = "Approve or reject vehicle compliance")
    public ResponseEntity<ApiResponse<VehicleResponse>> reviewVehicleCompliance(
            Authentication authentication,
            @PathVariable UUID vehicleId,
            @Valid @RequestBody AdminReviewRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminVerificationService.reviewVehicleCompliance(authentication, vehicleId, request),
                "Vehicle compliance review recorded",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/vehicles/{vehicleId}/documents")
    @Operation(summary = "List vehicle compliance documents for admin review")
    public ResponseEntity<ApiResponse<List<VehicleDocumentResponse>>> listVehicleDocuments(
            Authentication authentication,
            @PathVariable UUID vehicleId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminVerificationService.listVehicleDocuments(authentication, vehicleId),
                "Vehicle documents fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/vehicles/{vehicleId}/documents/{documentId}/download")
    @Operation(summary = "Create a short-lived signed preview URL and metadata for a vehicle document")
    public ResponseEntity<ApiResponse<SignedDownloadUrlResponse>> getVehicleDocumentPreview(
            Authentication authentication,
            @PathVariable UUID vehicleId,
            @PathVariable UUID documentId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminVerificationService.createVehicleDocumentPreview(authentication, vehicleId, documentId),
                "Signed document preview created",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/vehicles/{vehicleId}/documents/{documentId}/file")
    @Operation(summary = "Securely stream a vehicle compliance document from private storage for preview or download")
    public ResponseEntity<byte[]> streamVehicleDocumentFile(
            Authentication authentication,
            @PathVariable UUID vehicleId,
            @PathVariable UUID documentId,
            @RequestParam(defaultValue = "false") boolean download
    ) {
        return buildFileResponse(
                adminVerificationService.downloadVehicleDocumentFile(authentication, vehicleId, documentId),
                download
        );
    }

    @PutMapping("/vehicles/{vehicleId}/documents/{documentId}/review")
    @Operation(summary = "Approve or reject a vehicle compliance document")
    public ResponseEntity<ApiResponse<VehicleDocumentResponse>> reviewVehicleDocument(
            Authentication authentication,
            @PathVariable UUID vehicleId,
            @PathVariable UUID documentId,
            @Valid @RequestBody AdminReviewRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminVerificationService.reviewVehicleDocument(authentication, vehicleId, documentId, request),
                "Vehicle document review recorded",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    private ResponseEntity<byte[]> buildFileResponse(DocumentFilePayload payload, boolean download) {
        MediaType mediaType = MediaType.parseMediaType(
                payload.contentType() != null && !payload.contentType().isBlank()
                        ? payload.contentType()
                        : MediaType.APPLICATION_OCTET_STREAM_VALUE
        );
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(payload.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(payload.bytes().length)
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(payload.bytes());
    }
}
