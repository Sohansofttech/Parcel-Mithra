package com.logistics.platform.dispatch.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.dispatch.dto.AdminAssignDriverRequest;
import com.logistics.platform.dispatch.dto.DispatchResultResponse;
import com.logistics.platform.dispatch.service.DispatchService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/admin/bookings")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Admin Dispatch", description = "Super Admin booking dispatch, manual assignment, and reassignment APIs")
@SecurityRequirement(name = "bearer-jwt")
public class AdminDispatchController {

    private final DispatchService dispatchService;
    private final CurrentUserService currentUserService;

    public AdminDispatchController(DispatchService dispatchService, CurrentUserService currentUserService) {
        this.dispatchService = dispatchService;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/{bookingId}/dispatch")
    @Operation(summary = "Initiate automated dispatch search and offer the next eligible driver")
    public ResponseEntity<ApiResponse<DispatchResultResponse>> dispatchBooking(@PathVariable UUID bookingId) {
        return ok(dispatchService.dispatchBooking(bookingId, currentUserService.requireUserId()), "Booking dispatch evaluated");
    }

    @PostMapping("/{bookingId}/assign")
    @Operation(summary = "Manually assign or reassign a driver and vehicle to a booking")
    public ResponseEntity<ApiResponse<DispatchResultResponse>> assignOrReassign(
            @PathVariable UUID bookingId,
            @Valid @RequestBody AdminAssignDriverRequest request
    ) {
        return ok(
                dispatchService.adminAssignOrReassign(bookingId, request, currentUserService.requireUserId()),
                "Booking assignment updated"
        );
    }

    @GetMapping("/{bookingId}/assignments")
    @Operation(summary = "List assignment attempts and status history for a booking")
    public ResponseEntity<ApiResponse<List<DispatchResultResponse>>> listAssignments(@PathVariable UUID bookingId) {
        return ok(dispatchService.listBookingAssignments(bookingId), "Booking assignments retrieved");
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T data, String message) {
        return ResponseEntity.ok(ApiResponse.ok(data, message, MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)));
    }
}
