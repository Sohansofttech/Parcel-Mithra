package com.logistics.platform.driver.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.delivery.service.DeliveryCompletionOtpService;
import com.logistics.platform.delivery.service.DeliveryCompletionOtpService.DeliveryOtpVerifyResult;
import com.logistics.platform.delivery.service.DeliveryCompletionOtpService.VerifyDeliveryOtpRequest;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import com.logistics.platform.driver.dto.TripTransitionRequest;
import com.logistics.platform.driver.service.DriverTripService;
import com.logistics.platform.security.CurrentUserService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController("driverTripController")
@RequestMapping(ApiConstants.API_V1_PREFIX + "/driver/trips")
@PreAuthorize("hasAnyRole('DRIVER', 'SUPER_ADMIN')")
@Tag(name = "Driver Trips & POD", description = "Active delivery trip execution, Pickup OTP verification, Proof of Delivery, and trip history APIs")
@SecurityRequirement(name = "bearer-jwt")
public class DriverTripController {

    private final DriverTripService driverTripService;
    private final DeliveryCompletionOtpService deliveryOtpService;
    private final CurrentUserService currentUserService;

    public DriverTripController(
            DriverTripService driverTripService,
            DeliveryCompletionOtpService deliveryOtpService,
            CurrentUserService currentUserService
    ) {
        this.driverTripService = driverTripService;
        this.deliveryOtpService = deliveryOtpService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/active")
    @Operation(summary = "Get current active delivery trip for the authenticated driver")
    public ResponseEntity<ApiResponse<DriverActiveTripDto>> getActiveTrip() {
        DriverActiveTripDto active = driverTripService.getActiveTrip(currentUserService.requireUserId());
        String message = active != null ? "Active trip retrieved" : "No active trip";
        return ResponseEntity.ok(ApiResponse.ok(active, message, correlationId()));
    }

    @PostMapping("/{tripId}/transition")
    @Operation(summary = "Advance an active trip through allowed server-validated stages")
    public ResponseEntity<ApiResponse<DriverActiveTripDto>> transitionTrip(
            @PathVariable UUID tripId,
            @Valid @RequestBody TripTransitionRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverTripService.transitionTrip(currentUserService.requireUserId(), tripId, request),
                "Trip status updated",
                correlationId()
        ));
    }

    @PostMapping("/{tripId}/pod/upload-url")
    @Operation(summary = "Issue a private signed upload URL for Proof of Delivery photo or recipient signature")
    public ResponseEntity<ApiResponse<DocumentUploadUrlResponse>> createPodUploadUrl(
            @PathVariable UUID tripId,
            @Valid @RequestBody PodUploadUrlRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverTripService.createPodUploadUrl(currentUserService.requireUserId(), tripId, request),
                "POD signed upload URL created",
                correlationId()
        ));
    }

    @PostMapping("/{tripId}/verify-delivery-otp")
    @Operation(summary = "Verify the customer's 6-digit drop-off Delivery Completion OTP before final handover")
    public ResponseEntity<ApiResponse<DeliveryOtpVerifyResult>> verifyDeliveryOtp(
            @PathVariable UUID tripId,
            @RequestBody VerifyDeliveryOtpRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                deliveryOtpService.verifyForDriver(tripId, currentUserService.requireUserId(), request != null ? request.otp() : null),
                "Delivery completion OTP verified",
                correlationId()
        ));
    }

    @PostMapping("/{tripId}/pod")
    @Operation(summary = "Submit Proof of Delivery, complete trip, and append driver_earnings ledger")
    public ResponseEntity<ApiResponse<DriverTripHistoryItemDto>> submitPod(
            @PathVariable UUID tripId,
            @Valid @RequestBody SubmitPodRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverTripService.submitProofOfDelivery(currentUserService.requireUserId(), tripId, request),
                "Proof of Delivery submitted",
                correlationId()
        ));
    }

    @GetMapping("/history")
    @Operation(summary = "List completed, cancelled, or expired trips with Proof of Delivery summary")
    public ResponseEntity<ApiResponse<List<DriverTripHistoryItemDto>>> getTripHistory(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverTripService.getTripHistory(currentUserService.requireUserId(), status, query),
                "Trip history retrieved",
                correlationId()
        ));
    }

    private static String correlationId() {
        return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);
    }
}
