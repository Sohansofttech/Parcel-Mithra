package com.logistics.platform.driver.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.driver.dto.CreateSupportTicketRequest;
import com.logistics.platform.driver.dto.DriverSupportTicketDto;
import com.logistics.platform.driver.service.DriverSupportService;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/driver/support/tickets")
@PreAuthorize("hasAnyRole('DRIVER', 'SUPER_ADMIN')")
@Tag(name = "Driver Support", description = "Driver support ticket creation and status tracking APIs")
@SecurityRequirement(name = "bearer-jwt")
public class DriverSupportController {

    private final DriverSupportService driverSupportService;
    private final CurrentUserService currentUserService;

    public DriverSupportController(
            DriverSupportService driverSupportService,
            CurrentUserService currentUserService
    ) {
        this.driverSupportService = driverSupportService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @Operation(summary = "List support tickets submitted by the authenticated driver")
    public ResponseEntity<ApiResponse<List<DriverSupportTicketDto>>> listTickets() {
        return ResponseEntity.ok(ApiResponse.ok(
                driverSupportService.listTickets(currentUserService.requireUserId()),
                "Support tickets retrieved",
                correlationId()
        ));
    }

    @PostMapping
    @Operation(summary = "Create a new support ticket for operations review")
    public ResponseEntity<ApiResponse<DriverSupportTicketDto>> createTicket(
            @Valid @RequestBody CreateSupportTicketRequest request
    ) {
        DriverSupportTicketDto created = driverSupportService.createTicket(currentUserService.requireUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Support ticket created", correlationId()));
    }

    private static String correlationId() {
        return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);
    }
}
