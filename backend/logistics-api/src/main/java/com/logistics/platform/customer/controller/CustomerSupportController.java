package com.logistics.platform.customer.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.customer.service.CustomerSupportService;
import com.logistics.platform.customer.service.CustomerSupportService.CreateCustomerTicketRequest;
import com.logistics.platform.customer.service.CustomerSupportService.CustomerSupportTicketDto;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/customers/support/tickets")
@PreAuthorize("hasAnyRole('CUSTOMER', 'SUPER_ADMIN')")
@Tag(name = "Customer Support", description = "Customer booking, payment, and delivery support ticket APIs")
@SecurityRequirement(name = "bearer-jwt")
public class CustomerSupportController {

    private final CustomerSupportService supportService;
    private final CurrentUserService currentUserService;

    public CustomerSupportController(
            CustomerSupportService supportService,
            CurrentUserService currentUserService
    ) {
        this.supportService = supportService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @Operation(summary = "List support tickets raised by the authenticated customer")
    public ResponseEntity<ApiResponse<List<CustomerSupportTicketDto>>> listMyTickets() {
        return ResponseEntity.ok(ApiResponse.ok(
                supportService.listTickets(currentUserService.requireUserId()),
                "Support tickets retrieved",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PostMapping
    @Operation(summary = "Create a customer support ticket")
    public ResponseEntity<ApiResponse<CustomerSupportTicketDto>> createTicket(
            @Valid @RequestBody CreateCustomerTicketRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                supportService.createTicket(currentUserService.requireUserId(), request),
                "Support ticket created",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }
}
