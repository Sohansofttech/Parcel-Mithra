package com.logistics.platform.notification.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.common.response.PageResponse;
import com.logistics.platform.notification.service.CustomerNotificationService;
import com.logistics.platform.notification.service.CustomerNotificationService.MarkAllReadResponse;
import com.logistics.platform.notification.service.CustomerNotificationService.NotificationItemDto;
import com.logistics.platform.notification.service.CustomerNotificationService.UnreadCountDto;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/customers/notifications")
@PreAuthorize("hasAnyRole('CUSTOMER', 'SUPER_ADMIN')")
@Tag(name = "Customer Notifications", description = "Customer booking, payment, pickup, transit, and delivery notifications")
@SecurityRequirement(name = "bearer-jwt")
public class CustomerNotificationController {

    private final CustomerNotificationService notificationService;
    private final CurrentUserService currentUserService;

    public CustomerNotificationController(
            CustomerNotificationService notificationService,
            CurrentUserService currentUserService
    ) {
        this.notificationService = notificationService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @Operation(summary = "List paginated notifications for the authenticated customer")
    public ResponseEntity<ApiResponse<PageResponse<NotificationItemDto>>> list(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(
                notificationService.listForUser(currentUserService.requireUserId(), unreadOnly, page, size),
                "Notifications retrieved"
        );
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Get unread notification count for the authenticated customer")
    public ResponseEntity<ApiResponse<UnreadCountDto>> unreadCount() {
        return ok(notificationService.countUnread(currentUserService.requireUserId()), "Unread count retrieved");
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark a single notification as read (ownership enforced)")
    public ResponseEntity<ApiResponse<NotificationItemDto>> markRead(@PathVariable UUID id) {
        return ok(notificationService.markAsRead(currentUserService.requireUserId(), id), "Notification marked as read");
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Mark all unread notifications as read for the authenticated customer")
    public ResponseEntity<ApiResponse<MarkAllReadResponse>> markAllRead() {
        return ok(notificationService.markAllAsRead(currentUserService.requireUserId()), "All notifications marked as read");
    }

    private <T> ResponseEntity<ApiResponse<T>> ok(T data, String message) {
        return ResponseEntity.ok(ApiResponse.ok(data, message, MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)));
    }
}
