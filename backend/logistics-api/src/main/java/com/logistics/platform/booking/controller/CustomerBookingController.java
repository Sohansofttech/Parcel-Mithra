package com.logistics.platform.booking.controller;

import com.logistics.platform.booking.dto.BookingResponse;
import com.logistics.platform.booking.dto.CancelBookingRequest;
import com.logistics.platform.booking.dto.CreateBookingRequest;
import com.logistics.platform.booking.dto.CustomerBookingTrackingDto;
import com.logistics.platform.booking.service.BookingService;
import com.logistics.platform.booking.service.BookingService.BookingCreationResult;
import com.logistics.platform.booking.service.BookingService.PickupOtpIssuedResponse;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.common.response.PageResponse;
import com.logistics.platform.delivery.service.DeliveryCompletionOtpService;
import com.logistics.platform.delivery.service.DeliveryCompletionOtpService.DeliveryOtpIssuedResponse;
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

import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/customers/bookings")
@PreAuthorize("hasAnyRole('CUSTOMER', 'SUPER_ADMIN')")
@Tag(name = "Customer Bookings", description = "Customer two-wheeler booking creation, retrieval, and cancellation APIs")
@SecurityRequirement(name = "bearer-jwt")
public class CustomerBookingController {

    private final BookingService bookingService;
    private final DeliveryCompletionOtpService deliveryOtpService;
    private final CurrentUserService currentUserService;

    public CustomerBookingController(
            BookingService bookingService,
            DeliveryCompletionOtpService deliveryOtpService,
            CurrentUserService currentUserService
    ) {
        this.bookingService = bookingService;
        this.deliveryOtpService = deliveryOtpService;
        this.currentUserService = currentUserService;
    }

    @PostMapping
    @Operation(summary = "Create a delivery booking from a valid saved price quote")
    public ResponseEntity<ApiResponse<BookingResponse>> createBooking(
            @Valid @RequestBody CreateBookingRequest request
    ) {
        BookingCreationResult result = bookingService.createBooking(request, currentUserService.requireUserId());
        return ResponseEntity.status(result.httpStatus())
                .body(ApiResponse.ok(result.booking(), "Booking created", correlationId()));
    }

    @GetMapping
    @Operation(summary = "List bookings for the authenticated customer")
    public ResponseEntity<ApiResponse<PageResponse<BookingResponse>>> listBookings(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                bookingService.listCustomerBookings(currentUserService.requireUserId(), page, size),
                "Bookings retrieved",
                correlationId()
        ));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a customer booking by ID")
    public ResponseEntity<ApiResponse<BookingResponse>> getBooking(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(
                bookingService.getCustomerBooking(id, currentUserService.requireUserId()),
                "Booking retrieved",
                correlationId()
        ));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel a customer booking before driver assignment")
    public ResponseEntity<ApiResponse<BookingResponse>> cancelBooking(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) CancelBookingRequest request
    ) {
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(ApiResponse.ok(
                bookingService.cancelCustomerBooking(id, reason, currentUserService.requireUserId()),
                "Booking cancelled",
                correlationId()
        ));
    }

    @PostMapping("/{id}/delivery-otp")
    @Operation(summary = "Generate a 6-digit expiring single-use drop-off Delivery Completion OTP")
    public ResponseEntity<ApiResponse<DeliveryOtpIssuedResponse>> requestDeliveryOtp(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(
                deliveryOtpService.generateForCustomer(id, currentUserService.requireUserId()),
                "Delivery completion OTP generated",
                correlationId()
        ));
    }

    @PostMapping("/{id}/pickup-otp")
    @Operation(summary = "Generate or rotate the 4-digit sender Pickup OTP for an assigned booking")
    public ResponseEntity<ApiResponse<PickupOtpIssuedResponse>> requestPickupOtp(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(
                bookingService.generatePickupOtp(id, currentUserService.requireUserId()),
                "Pickup OTP generated",
                correlationId()
        ));
    }

    private static String correlationId() {
        return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);
    }
}
