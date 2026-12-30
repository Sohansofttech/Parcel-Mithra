package com.logistics.platform.tracking.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.security.CurrentUserService;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest.DriverLocationAckDto;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.service.TrackingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/tracking")
@PreAuthorize("hasAnyRole('DRIVER', 'SUPER_ADMIN')")
@Tag(name = "Driver Location Telemetry", description = "Active delivery GPS location publishing APIs")
@SecurityRequirement(name = "bearer-jwt")
public class DriverTrackingController {

    private final TrackingService trackingService;
    private final CurrentUserService currentUserService;

    public DriverTrackingController(
            TrackingService trackingService,
            CurrentUserService currentUserService
    ) {
        this.trackingService = trackingService;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/driver-location")
    @Operation(summary = "Publish real device GPS location for an active trip owned by the authenticated driver")
    public ResponseEntity<ApiResponse<DriverLocationAckDto>> publishDriverLocation(
            @Valid @RequestBody DriverLocationUpdateRequest request
    ) {
        if (request.bookingId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Booking ID is required.");
        }
        LocationAckResponse ack = trackingService.recordLocation(
                request.bookingId(),
                request,
                currentUserService.requireUserId()
        );
        return ResponseEntity.ok(ApiResponse.ok(
                new DriverLocationAckDto(ack.locationId(), ack.bookingId(), ack.recordedAt()),
                ack.throttled() ? "Driver location throttled" : "Driver location recorded",
                correlationId()
        ));
    }

    private static String correlationId() {
        return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);
    }
}
