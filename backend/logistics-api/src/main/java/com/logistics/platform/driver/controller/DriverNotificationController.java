package com.logistics.platform.driver.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.driver.dto.DriverNotificationDto;
import com.logistics.platform.driver.service.DriverNotificationService;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/drivers/notifications")
@PreAuthorize("hasAnyRole('DRIVER', 'SUPER_ADMIN')")
@Tag(name = "Driver Notifications", description = "Driver in-app notification retrieval and read-state updates")
@SecurityRequirement(name = "bearer-jwt")
public class DriverNotificationController {

    private final DriverNotificationService driverNotificationService;
    private final CurrentUserService currentUserService;

    public DriverNotificationController(
            DriverNotificationService driverNotificationService,
            CurrentUserService currentUserService
    ) {
        this.driverNotificationService = driverNotificationService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @Operation(summary = "List notifications for the authenticated driver")
    public ResponseEntity<ApiResponse<List<DriverNotificationDto>>> listNotifications() {
        return ResponseEntity.ok(ApiResponse.ok(
                driverNotificationService.listNotifications(currentUserService.requireUserId()),
                "Notifications retrieved",
                correlationId()
        ));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark a driver notification as read")
    public ResponseEntity<ApiResponse<DriverNotificationDto>> markAsRead(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverNotificationService.markAsRead(currentUserService.requireUserId(), id),
                "Notification marked as read",
                correlationId()
        ));
    }

    private static String correlationId() {
        return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);
    }
}
