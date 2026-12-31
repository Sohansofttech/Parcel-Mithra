package com.logistics.platform.booking.service;

import com.logistics.platform.booking.dto.BookingResponse;
import com.logistics.platform.booking.dto.CreateBookingRequest;
import com.logistics.platform.booking.dto.CustomerBookingTrackingDto;
import com.logistics.platform.common.response.PageResponse;

import java.time.Instant;
import java.util.UUID;

/**
 * Customer booking creation, retrieval, tracking, and cancellation service.
 */
public interface BookingService {

    BookingCreationResult createBooking(CreateBookingRequest request, UUID authenticatedUserId);

    BookingResponse getCustomerBooking(UUID bookingId, UUID authenticatedUserId);

    CustomerBookingTrackingDto getCustomerBookingTracking(UUID bookingId, UUID authenticatedUserId);

    PageResponse<BookingResponse> listCustomerBookings(UUID authenticatedUserId, int page, int size);

    BookingResponse cancelCustomerBooking(UUID bookingId, String reason, UUID authenticatedUserId);

    PickupOtpIssuedResponse generatePickupOtp(UUID bookingId, UUID authenticatedUserId);

    record BookingCreationResult(int httpStatus, BookingResponse booking) {
    }

    record PickupOtpIssuedResponse(
            UUID bookingId,
            String bookingNumber,
            String otpType,
            String otp,
            Instant expiresAt
    ) {
    }
}
