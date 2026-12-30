package com.logistics.platform.tracking.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.security.CurrentUserService;
import com.logistics.platform.security.SecurityUtils;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse;
import com.logistics.platform.tracking.service.TrackingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/customers/bookings")
@PreAuthorize("hasAnyRole('CUSTOMER', 'SUPER_ADMIN')")
@Tag(name = "Customer Tracking", description = "Customer live shipment tracking and event timeline APIs")
@SecurityRequirement(name = "bearer-jwt")
public class CustomerTrackingController {

    private final TrackingService trackingService;
    private final CurrentUserService currentUserService;

    public CustomerTrackingController(TrackingService trackingService, CurrentUserService currentUserService) {
        this.trackingService = trackingService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/{bookingId}/tracking")
    @Operation(summary = "Get live tracking status, events, and latest driver GPS location for a booking")
    public ResponseEntity<ApiResponse<CustomerTrackingResponse>> getTracking(
            @PathVariable UUID bookingId,
            Authentication authentication
    ) {
        boolean isAdmin = SecurityUtils.hasRole(authentication, RoleName.SUPER_ADMIN);
        CustomerTrackingResponse response = trackingService.getCustomerTracking(
                bookingId,
                currentUserService.requireUserId(),
                isAdmin
        );
        return ResponseEntity.ok(ApiResponse.ok(
                response,
                "Tracking details retrieved",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }
}
