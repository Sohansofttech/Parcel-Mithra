package com.logistics.platform.tracking.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import com.logistics.platform.security.CurrentUserService;
import com.logistics.platform.tracking.dto.DriverActiveTripResponse;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.dto.TripTransitionRequest;
import com.logistics.platform.tracking.service.PodService;
import com.logistics.platform.tracking.service.TrackingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController("trackingDriverTripController")
@RequestMapping(ApiConstants.API_V1_PREFIX + "/drivers/trips")
@PreAuthorize("hasRole('DRIVER')")
@Tag(name = "Driver Trips & Tracking", description = "Authenticated driver active trip lifecycle and GPS telemetry APIs")
@SecurityRequirement(name = "bearer-jwt")
public class DriverTripController {

    private final TrackingService trackingService;
    private final PodService podService;
    private final CurrentUserService currentUserService;

    public DriverTripController(
            TrackingService trackingService,
            PodService podService,
            CurrentUserService currentUserService
    ) {
        this.trackingService = trackingService;
        this.podService = podService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/active")
    @Operation(summary = "Get the authenticated driver's current active trip")
    public ResponseEntity<ApiResponse<DriverActiveTripResponse>> getActiveTrip() {
        DriverActiveTripResponse trip = trackingService.getActiveTrip(currentUserService.requireUserId());
        return ok(trip, trip != null ? "Active trip retrieved" : "No active trip");
    }

    @PostMapping("/{bookingId}/transition")
    @Operation(summary = "Advance or cancel the active trip along canonical BookingStatus transitions")
    public ResponseEntity<ApiResponse<DriverActiveTripResponse>> transitionTrip(
            @PathVariable UUID bookingId,
            @Valid @RequestBody TripTransitionRequest request
    ) {
        return ok(
                trackingService.transitionTrip(bookingId, request, currentUserService.requireUserId()),
                "Trip status updated"
        );
    }

    @PostMapping("/{bookingId}/location")
    @Operation(summary = "Submit a driver GPS location update for an active trip (5-second throttled)")
    public ResponseEntity<ApiResponse<LocationAckResponse>> recordLocation(
            @PathVariable UUID bookingId,
            @Valid @RequestBody DriverLocationUpdateRequest request
    ) {
        return ok(
                trackingService.recordLocation(bookingId, request, currentUserService.requireUserId()),
                "Location processed"
        );
    }

    @PostMapping("/{bookingId}/pod/upload-url")
    @Operation(summary = "Issue a private signed upload URL for Proof of Delivery photo or recipient signature")
    public ResponseEntity<ApiResponse<DocumentUploadUrlResponse>> createPodUploadUrl(
            @PathVariable UUID bookingId,
            @Valid @RequestBody PodUploadUrlRequest request
    ) {
        return ok(
                podService.createPodUploadUrl(currentUserService.requireUserId(), bookingId, request),
                "POD signed upload URL created"
        );
    }

    @PostMapping("/{bookingId}/pod")
    @Operation(summary = "Submit Proof of Delivery, complete trip, and append driver earnings ledger")
    public ResponseEntity<ApiResponse<DriverTripHistoryItemDto>> submitPod(
            @PathVariable UUID bookingId,
            @Valid @RequestBody SubmitPodRequest request
    ) {
        return ok(
                podService.submitProofOfDelivery(currentUserService.requireUserId(), bookingId, request),
                "Proof of Delivery submitted"
        );
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T data, String message) {
        return ResponseEntity.ok(ApiResponse.ok(data, message, MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)));
    }
}
