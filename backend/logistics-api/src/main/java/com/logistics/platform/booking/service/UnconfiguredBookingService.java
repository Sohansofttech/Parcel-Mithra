package com.logistics.platform.booking.service;

import com.logistics.platform.booking.dto.BookingResponse;
import com.logistics.platform.booking.dto.CreateBookingRequest;
import com.logistics.platform.booking.dto.CustomerBookingTrackingDto;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.response.PageResponse;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredBookingService implements BookingService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override
    public BookingCreationResult createBooking(CreateBookingRequest request, UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public BookingResponse getCustomerBooking(UUID bookingId, UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public CustomerBookingTrackingDto getCustomerBookingTracking(UUID bookingId, UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public PageResponse<BookingResponse> listCustomerBookings(UUID authenticatedUserId, int page, int size) {
        throw notConfigured();
    }

    @Override
    public BookingResponse cancelCustomerBooking(UUID bookingId, String reason, UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public PickupOtpIssuedResponse generatePickupOtp(UUID bookingId, UUID authenticatedUserId) {
        throw notConfigured();
    }
}
