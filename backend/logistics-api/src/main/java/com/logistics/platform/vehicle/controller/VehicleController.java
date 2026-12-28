package com.logistics.platform.vehicle.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.storage.SignedDownloadUrlResponse;
import com.logistics.platform.vehicle.dto.CreateVehicleDocumentRequest;
import com.logistics.platform.vehicle.dto.VehicleCategoryResponse;
import com.logistics.platform.vehicle.dto.VehicleDocumentResponse;
import com.logistics.platform.vehicle.dto.VehicleRequest;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import com.logistics.platform.vehicle.service.VehicleService;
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
@RequestMapping(ApiConstants.API_V1_PREFIX + "/vehicles")
@Tag(name = "Vehicles & Fleet", description = "Vehicle categories, registration, compliance, and private vehicle documents")
@SecurityRequirement(name = "bearer-jwt")
public class VehicleController {

    private final VehicleService vehicleService;

    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    @GetMapping("/categories")
    @Operation(summary = "List active vehicle categories")
    public ResponseEntity<ApiResponse<List<VehicleCategoryResponse>>> listCategories() {
        return ResponseEntity.ok(ApiResponse.ok(
                vehicleService.listActiveCategories(),
                "Vehicle categories fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping
    @Operation(summary = "List vehicles (driver's own vehicles, or all for SUPER_ADMIN)")
    public ResponseEntity<ApiResponse<List<VehicleResponse>>> listVehicles(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok(
                vehicleService.listVehicles(authentication),
                "Vehicles fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get vehicle details")
    public ResponseEntity<ApiResponse<VehicleResponse>> getVehicle(
            Authentication authentication,
            @PathVariable("id") UUID vehicleId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                vehicleService.getVehicle(authentication, vehicleId),
                "Vehicle fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PostMapping
    @Operation(summary = "Register a new vehicle")
    public ResponseEntity<ApiResponse<VehicleResponse>> registerVehicle(
            Authentication authentication,
            @Valid @RequestBody VehicleRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                vehicleService.registerVehicle(authentication, request),
                "Vehicle registered",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update vehicle details")
    public ResponseEntity<ApiResponse<VehicleResponse>> updateVehicle(
            Authentication authentication,
            @PathVariable("id") UUID vehicleId,
            @Valid @RequestBody VehicleRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                vehicleService.updateVehicle(authentication, vehicleId, request),
                "Vehicle updated",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/{id}/documents")
    @Operation(summary = "List vehicle compliance documents")
    public ResponseEntity<ApiResponse<List<VehicleDocumentResponse>>> listDocuments(
            Authentication authentication,
            @PathVariable("id") UUID vehicleId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                vehicleService.listDocuments(authentication, vehicleId),
                "Vehicle documents fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PostMapping("/{id}/documents")
    @Operation(
            summary = "Register vehicle compliance document upload",
            description = "Creates document metadata in vehicle_documents (PENDING review) and returns a private signed upload URL when Supabase Storage is configured."
    )
    public ResponseEntity<ApiResponse<VehicleDocumentResponse>> registerDocument(
            Authentication authentication,
            @PathVariable("id") UUID vehicleId,
            @Valid @RequestBody CreateVehicleDocumentRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                vehicleService.registerDocument(authentication, vehicleId, request),
                "Vehicle document registered",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/{id}/documents/{docId}/download")
    @Operation(
            summary = "Generate signed download URL for vehicle document",
            description = "Returns a short-lived signed download URL for a private vehicle document after ownership/role verification."
    )
    public ResponseEntity<ApiResponse<SignedDownloadUrlResponse>> getDocumentDownloadUrl(
            Authentication authentication,
            @PathVariable("id") UUID vehicleId,
            @PathVariable("docId") UUID documentId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                vehicleService.getDocumentDownloadUrl(authentication, vehicleId, documentId),
                "Signed download URL generated",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }
}
