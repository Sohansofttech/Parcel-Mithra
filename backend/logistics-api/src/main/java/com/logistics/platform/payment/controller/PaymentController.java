package com.logistics.platform.payment.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.payment.service.PaymentService;
import com.logistics.platform.payment.service.PaymentService.OrderResponse;
import com.logistics.platform.payment.service.PaymentService.PaymentView;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Razorpay TEST-mode order, verification, webhook, and authorized provider refund APIs.
 * Uses {@code /payments/admin/{id}/razorpay-refund} so it does not collide with
 * {@code AdminOperationsController}'s {@code /admin/payments/{paymentId}/refund}.
 */
@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/payments")
@Tag(name = "Payments", description = "Razorpay TEST mode orders, signature verification, webhooks, and refunds")
public class PaymentController {

    private final PaymentService paymentService;
    private final CurrentUserService currentUserService;

    public PaymentController(PaymentService paymentService, CurrentUserService currentUserService) {
        this.paymentService = paymentService;
        this.currentUserService = currentUserService;
    }

    public record CreateOrderRequest(@NotNull UUID bookingId) {
    }

    public record VerifyPaymentRequest(
            @NotBlank String razorpayOrderId,
            @NotBlank String razorpayPaymentId,
            @NotBlank String razorpaySignature
    ) {
    }

    public record RefundRequest(BigDecimal amountInr, @NotBlank String reason) {
    }

    @PostMapping("/orders")
    @PreAuthorize("hasAnyRole('CUSTOMER','SUPER_ADMIN')")
    @Operation(summary = "Create a Razorpay TEST order for an authoritative booking fare")
    public ResponseEntity<ApiResponse<OrderResponse>> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        return ok(paymentService.createOrderForBooking(request.bookingId(), currentUserService.requireUserId()), "Payment order created");
    }

    @PostMapping("/cod")
    @PreAuthorize("hasAnyRole('CUSTOMER','SUPER_ADMIN')")
    @Operation(summary = "Confirm Cash on Delivery payment and initiate driver dispatch")
    public ResponseEntity<ApiResponse<PaymentView>> confirmCashOnDelivery(@Valid @RequestBody CreateOrderRequest request) {
        return ok(paymentService.recordCodPayment(request.bookingId(), currentUserService.requireUserId()), "Cash on Delivery confirmed");
    }

    @PostMapping("/verify")
    @PreAuthorize("hasAnyRole('CUSTOMER','SUPER_ADMIN')")
    @Operation(summary = "Verify Razorpay Checkout HMAC signature server-side")
    public ResponseEntity<ApiResponse<PaymentView>> verify(@Valid @RequestBody VerifyPaymentRequest request) {
        return ok(
                paymentService.verifyPayment(
                        currentUserService.requireUserId(),
                        request.razorpayOrderId(),
                        request.razorpayPaymentId(),
                        request.razorpaySignature()
                ),
                "Payment verified"
        );
    }

    @PostMapping("/webhook")
    @Operation(summary = "Razorpay HMAC-verified webhook receiver")
    public ResponseEntity<ApiResponse<Void>> webhook(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId
    ) {
        paymentService.processWebhook(rawBody, signature, eventId);
        return ok(null, "Webhook processed");
    }

    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('CUSTOMER','SUPER_ADMIN')")
    @Operation(summary = "List authenticated customer's payment records")
    public ResponseEntity<ApiResponse<List<PaymentView>>> listMine() {
        return ok(paymentService.listCustomerPayments(currentUserService.requireUserId()), "Payments retrieved");
    }

    @PostMapping("/admin/{id}/razorpay-refund")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Process an authorized Razorpay TEST refund (SUPER_ADMIN only)")
    public ResponseEntity<ApiResponse<Void>> refund(
            @PathVariable UUID id,
            @Valid @RequestBody RefundRequest request
    ) {
        paymentService.refundPayment(id, request.amountInr(), request.reason(), currentUserService.requireUserId());
        return ok(null, "Refund processed");
    }

    private <T> ResponseEntity<ApiResponse<T>> ok(T data, String message) {
        return ResponseEntity.ok(ApiResponse.ok(data, message, MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)));
    }
}
