package com.logistics.platform.vehicle.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.security.CurrentUserService;
import com.logistics.platform.vehicle.dto.SaveVehicleRequest;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import com.logistics.platform.vehicle.service.PostgresVehicleService;
import com.logistics.platform.vehicle.service.VehicleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/vehicles")
@PreAuthorize("hasAnyRole('DRIVER', 'SUPER_ADMIN')")
@Tag(name = "Driver Vehicles", description = "Two-wheeler vehicle registration and profile APIs for driver partners")
@SecurityRequirement(name = "bearer-jwt")
public class VehicleController {

    private final VehicleService vehicleService;
    private final CurrentUserService currentUserService;

    public VehicleController(VehicleService vehicleService, CurrentUserService currentUserService) {
        this.vehicleService = vehicleService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @Operation(summary = "Get the authenticated driver's registered two-wheeler vehicle")
    public ResponseEntity<ApiResponse<VehicleResponse>> getMyVehicle() {
        VehicleResponse vehicle = vehicleService.getDriverVehicle(currentUserService.requireUserId());
        String message = vehicle != null ? "Vehicle retrieved" : "No vehicle registered yet";
        return ResponseEntity.ok(ApiResponse.ok(vehicle, message, correlationId()));
    }

    @PostMapping
    @Operation(summary = "Register a new two-wheeler delivery vehicle (compliance starts in PENDING state)")
    public ResponseEntity<ApiResponse<VehicleResponse>> registerVehicle(
            @Valid @RequestBody SaveVehicleRequest request
    ) {
        PostgresVehicleService.validateTwoWheelerRequest(request);
        VehicleResponse created = vehicleService.registerVehicle(currentUserService.requireUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Two-wheeler vehicle registered", correlationId()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing two-wheeler vehicle owned by the authenticated driver")
    public ResponseEntity<ApiResponse<VehicleResponse>> updateVehicle(
            @PathVariable UUID id,
            @Valid @RequestBody SaveVehicleRequest request
    ) {
        PostgresVehicleService.validateTwoWheelerRequest(request);
        VehicleResponse updated = vehicleService.updateVehicle(currentUserService.requireUserId(), id, request);
        return ResponseEntity.ok(ApiResponse.ok(updated, "Two-wheeler vehicle updated", correlationId()));
    }

    private static String correlationId() {
        return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);
    }
}
