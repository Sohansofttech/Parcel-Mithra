package com.logistics.platform.dispatch.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.dispatch.dto.DeclineOfferRequest;
import com.logistics.platform.dispatch.dto.DispatchResultResponse;
import com.logistics.platform.dispatch.dto.DriverOfferResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController("dispatchDriverOfferController")
@RequestMapping(ApiConstants.API_V1_PREFIX + "/drivers/offers")
@PreAuthorize("hasRole('DRIVER')")
@Tag(name = "Driver Offers", description = "Authenticated driver delivery offer listing, acceptance, and decline APIs")
@SecurityRequirement(name = "bearer-jwt")
public class DriverOfferController {

    private final DispatchService dispatchService;
    private final CurrentUserService currentUserService;

    public DriverOfferController(DispatchService dispatchService, CurrentUserService currentUserService) {
        this.dispatchService = dispatchService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @Operation(summary = "List delivery offers for the authenticated driver")
    public ResponseEntity<ApiResponse<List<DriverOfferResponse>>> listOffers(
            @RequestParam(required = false) String status
    ) {
        return ok(dispatchService.listDriverOffers(currentUserService.requireUserId(), status), "Driver offers retrieved");
    }

    @GetMapping("/{assignmentId}")
    @Operation(summary = "Get a specific delivery offer for the authenticated driver")
    public ResponseEntity<ApiResponse<DriverOfferResponse>> getOffer(@PathVariable UUID assignmentId) {
        return ok(dispatchService.getDriverOffer(assignmentId, currentUserService.requireUserId()), "Driver offer retrieved");
    }

    @PostMapping("/{assignmentId}/accept")
    @Operation(summary = "Accept a delivery offer")
    public ResponseEntity<ApiResponse<DispatchResultResponse>> acceptOffer(@PathVariable UUID assignmentId) {
        return ok(dispatchService.acceptOffer(assignmentId, currentUserService.requireUserId()), "Delivery offer accepted");
    }

    @PostMapping("/{assignmentId}/decline")
    @Operation(summary = "Decline a delivery offer and trigger next candidate search")
    public ResponseEntity<ApiResponse<DispatchResultResponse>> declineOffer(
            @PathVariable UUID assignmentId,
            @Valid @RequestBody(required = false) DeclineOfferRequest request
    ) {
        String reason = request != null ? request.reason() : null;
        return ok(dispatchService.declineOffer(assignmentId, reason, currentUserService.requireUserId()), "Delivery offer declined");
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T data, String message) {
        return ResponseEntity.ok(ApiResponse.ok(data, message, MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)));
    }
}
