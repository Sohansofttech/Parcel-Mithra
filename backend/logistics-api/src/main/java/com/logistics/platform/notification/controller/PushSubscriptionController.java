package com.logistics.platform.notification.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.notification.service.WebPushService;
import com.logistics.platform.notification.service.WebPushService.PushStatusDto;
import com.logistics.platform.notification.service.WebPushService.PushSubscriptionInput;
import com.logistics.platform.notification.service.WebPushService.VapidPublicKeyDto;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated Web Push (VAPID) subscription and preference endpoints.
 * Strictly scopes all operations to the authenticated user UUID ({@code sub});
 * never exposes {@code VAPID_PRIVATE_KEY}.
 */
@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/notifications/push")
@PreAuthorize("hasAnyRole('CUSTOMER', 'DRIVER', 'SUPER_ADMIN')")
@Tag(name = "Web Push Notifications", description = "VAPID Web Push subscription registration and preferences")
@SecurityRequirement(name = "bearer-jwt")
public class PushSubscriptionController {

    private final WebPushService webPushService;
    private final CurrentUserService currentUserService;

    public PushSubscriptionController(WebPushService webPushService, CurrentUserService currentUserService) {
        this.webPushService = webPushService;
        this.currentUserService = currentUserService;
    }

    public record PushKeysDto(@NotBlank String p256dh, @NotBlank String auth) {
    }

    public record SubscribeRequest(
            @NotBlank String endpoint,
            @NotNull @Valid PushKeysDto keys
    ) {
    }

    public record PreferenceRequest(boolean pushEnabled) {
    }

    @GetMapping("/vapid-public-key")
    @Operation(summary = "Get public VAPID applicationServerKey for browser push subscription")
    public ResponseEntity<ApiResponse<VapidPublicKeyDto>> getVapidPublicKey() {
        return ok(webPushService.getPublicKey(), "VAPID public key status retrieved");
    }

    @GetMapping("/status")
    @Operation(summary = "Get Web Push subscription and preference status for the authenticated user")
    public ResponseEntity<ApiResponse<PushStatusDto>> status() {
        return ok(webPushService.getStatus(currentUserService.requireUserId()), "Push status retrieved");
    }

    @PostMapping("/subscribe")
    @Operation(summary = "Register or refresh a Web Push subscription for the authenticated user")
    public ResponseEntity<ApiResponse<PushStatusDto>> subscribe(
            @Valid @RequestBody SubscribeRequest request,
            @RequestHeader(value = "User-Agent", required = false) String userAgent
    ) {
        PushStatusDto result = webPushService.subscribe(
                currentUserService.requireUserId(),
                new PushSubscriptionInput(request.endpoint(), request.keys().p256dh(), request.keys().auth(), userAgent)
        );
        return ok(result, "Push subscription registered");
    }

    @DeleteMapping("/unsubscribe")
    @Operation(summary = "Unsubscribe an active Web Push endpoint for the authenticated user")
    public ResponseEntity<ApiResponse<PushStatusDto>> unsubscribe(@RequestParam(required = false) String endpoint) {
        return ok(webPushService.unsubscribe(currentUserService.requireUserId(), endpoint), "Push subscription removed");
    }

    @PutMapping("/preferences")
    @Operation(summary = "Enable or pause Web Push delivery for the authenticated user")
    public ResponseEntity<ApiResponse<PushStatusDto>> updatePreferences(@RequestBody PreferenceRequest request) {
        return ok(webPushService.updatePreference(currentUserService.requireUserId(), request.pushEnabled()),
                "Push preferences updated");
    }

    private <T> ResponseEntity<ApiResponse<T>> ok(T data, String message) {
        return ResponseEntity.ok(ApiResponse.ok(data, message, MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)));
    }
}
