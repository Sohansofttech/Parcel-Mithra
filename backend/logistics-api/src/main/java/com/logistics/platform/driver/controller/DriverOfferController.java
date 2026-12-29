package com.logistics.platform.driver.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.driver.dto.DeclineOfferRequest;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverOfferDto;
import com.logistics.platform.driver.service.DriverOfferService;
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

@RestController("driverOfferController")
@RequestMapping(ApiConstants.API_V1_PREFIX + "/driver/offers")
@PreAuthorize("hasAnyRole('DRIVER', 'SUPER_ADMIN')")
@Tag(name = "Driver Job Offers", description = "Driver delivery job offers, details, atomic accept, and decline APIs")
@SecurityRequirement(name = "bearer-jwt")
public class DriverOfferController {

    private final DriverOfferService driverOfferService;
    private final CurrentUserService currentUserService;

    public DriverOfferController(
            DriverOfferService driverOfferService,
            CurrentUserService currentUserService
    ) {
        this.driverOfferService = driverOfferService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @Operation(summary = "List job offers assigned to the authenticated driver with optional status filter")
    public ResponseEntity<ApiResponse<List<DriverOfferDto>>> listOffers(
            @RequestParam(required = false) String status
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverOfferService.listOffers(currentUserService.requireUserId(), status),
                "Driver job offers retrieved",
                correlationId()
        ));
    }

    @GetMapping("/{jobId}")
    @Operation(summary = "Get details for a specific job offer owned by the authenticated driver")
    public ResponseEntity<ApiResponse<DriverOfferDto>> getOffer(@PathVariable UUID jobId) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverOfferService.getOffer(currentUserService.requireUserId(), jobId),
                "Driver job offer retrieved",
                correlationId()
        ));
    }

    @PostMapping("/{jobId}/accept")
    @Operation(summary = "Atomically accept a delivery job offer and transition to an active trip")
    public ResponseEntity<ApiResponse<DriverActiveTripDto>> acceptOffer(@PathVariable UUID jobId) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverOfferService.acceptOffer(currentUserService.requireUserId(), jobId),
                "Delivery job offer accepted",
                correlationId()
        ));
    }

    @PostMapping("/{jobId}/decline")
    @Operation(summary = "Decline an open delivery job offer with an optional reason")
    public ResponseEntity<ApiResponse<DriverOfferDto>> declineOffer(
            @PathVariable UUID jobId,
            @Valid @RequestBody(required = false) DeclineOfferRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverOfferService.declineOffer(currentUserService.requireUserId(), jobId, request),
                "Delivery job offer declined",
                correlationId()
        ));
    }

    private static String correlationId() {
        return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);
    }
}
