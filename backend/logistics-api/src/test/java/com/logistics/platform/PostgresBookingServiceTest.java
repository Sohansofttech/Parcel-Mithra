package com.logistics.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.logistics.platform.booking.dto.BookingResponse;
import com.logistics.platform.booking.dto.BookingResponse.BookingStopView;
import com.logistics.platform.booking.dto.BookingResponse.FareBreakdownView;
import com.logistics.platform.booking.dto.BookingStopRequest;
import com.logistics.platform.booking.dto.CreateBookingRequest;
import com.logistics.platform.booking.service.BookingService.BookingCreationResult;
import com.logistics.platform.booking.service.PostgresBookingService;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class PostgresBookingServiceTest {

    private JdbcTemplate jdbc;
    private ObjectMapper objectMapper;
    private PostgresBookingService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID customerProfileId = UUID.randomUUID();
    private final UUID quoteId = UUID.randomUUID();
    private final UUID ruleId = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();
    private final UUID zoneId = UUID.randomUUID();
    private final UUID bookingId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        service = new PostgresBookingService(jdbc, objectMapper);
    }

    private CreateBookingRequest validRequest(String idempotencyKey) {
        return new CreateBookingRequest(
                quoteId,
                new BookingStopRequest("MG Road", "Metro", "Asha", "+919900001111", 12.9716, 77.5946, null),
                new BookingStopRequest("Koramangala", null, "Ravi", "+919900002222", 12.9352, 77.6245, null),
                "Documents",
                new BigDecimal("2.50"),
                null,
                idempotencyKey
        );
    }

    @Test
    void throwsNotFoundWhenCustomerProfileMissing() {
        when(jdbc.query(contains("FROM public.customer_profiles"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () -> service.createBooking(validRequest("key-1"), userId));
    }

    @Test
    void replaysStoredStatusAndBodyForMatchingIdempotencyKey() throws Exception {
        stubCustomerProfile();
        BookingResponse cached = new BookingResponse(
                bookingId, "PM-20261226-ABCD1234", "REQUESTED", quoteId, "SCOOTER", zoneId,
                "Documents", new BigDecimal("2.50"), new BigDecimal("3.00"), 14,
                new BigDecimal("50.40"), "INR", null, List.of(),
                new FareBreakdownView(
                        new BigDecimal("30.00"), new BigDecimal("10.00"), new BigDecimal("0.00"),
                        new BigDecimal("0.00"), new BigDecimal("5.00"), new BigDecimal("0.00"),
                        new BigDecimal("5.40"), new BigDecimal("50.40"), "INR"
                ),
                Instant.parse("2026-12-26T07:05:00Z")
        );
        String cachedJson = objectMapper.writeValueAsString(cached);

        // Compute the matching request hash by letting a first call or capturing the inserted hash:
        // We capture the request_hash passed to INSERT INTO public.idempotency_keys
        String[] capturedHash = new String[1];
        when(jdbc.update(contains("INSERT INTO public.idempotency_keys"), any(), eq(userId), any(), any()))
                .thenAnswer(inv -> {
                    capturedHash[0] = inv.getArgument(4);
                    return 0;
                });
        when(jdbc.query(contains("FROM public.idempotency_keys"), anyRowMapper(), any()))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getString("request_hash")).thenReturn(capturedHash[0]);
                    when(rs.getObject("response_status")).thenReturn(201);
                    when(rs.getString("response_body")).thenReturn(cachedJson);
                    when(rs.getBoolean("expired")).thenReturn(false);
                    return List.of(mapper.mapRow(rs, 0));
                });

        BookingCreationResult result = service.createBooking(validRequest("key-replay"), userId);

        assertEquals(201, result.httpStatus());
        assertEquals(bookingId, result.booking().bookingId());
        assertEquals("PM-20261226-ABCD1234", result.booking().bookingNumber());
    }

    @Test
    void rejectsIdempotencyKeyReuseWithDifferentPayload() {
        stubCustomerProfile();
        stubIdempotencyRow("different-hash-value", 201, "{}", false);

        ApiException ex = assertThrows(ApiException.class, () -> service.createBooking(validRequest("key-conflict"), userId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("IDEMPOTENCY_KEY_CONFLICT", ex.getErrorCode());
    }

    @Test
    void rejectsExpiredIdempotencyKeyWithExistingResponse() {
        stubCustomerProfile();
        stubIdempotencyRow("any-hash", 201, "{}", true);

        ApiException ex = assertThrows(ApiException.class, () -> service.createBooking(validRequest("key-exp"), userId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("IDEMPOTENCY_KEY_EXPIRED", ex.getErrorCode());
    }

    @Test
    void rejectsExpiredIncompleteIdempotencyKeyWhenBookingAlreadyExists() {
        stubCustomerProfile();
        stubIdempotencyRow("any-hash", null, null, true);
        when(jdbc.query(contains("FROM public.bookings WHERE idempotency_key"), anyRowMapper(), any()))
                .thenReturn(List.of(bookingId));

        ApiException ex = assertThrows(ApiException.class, () -> service.createBooking(validRequest("key-exp-inc"), userId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("IDEMPOTENCY_KEY_EXPIRED", ex.getErrorCode());
    }

    @Test
    void resetsExpiredIncompleteIdempotencyKeyWhenNoBookingExists() {
        stubCustomerProfile();
        stubIdempotencyRow("old-hash", null, null, true);
        when(jdbc.query(contains("FROM public.bookings WHERE idempotency_key"), anyRowMapper(), any()))
                .thenReturn(List.of());
        stubQuoteRow(false, false, 12.9716, 77.5946, 12.9352, 77.6245);
        when(jdbc.query(contains("FROM public.bookings WHERE price_quote_id"), anyRowMapper(), eq(quoteId)))
                .thenReturn(List.of());
        stubSuccessfulBookingWrites();

        BookingCreationResult result = service.createBooking(validRequest("key-exp-reset"), userId);

        assertEquals(201, result.httpStatus());
        verify(jdbc).update(contains("UPDATE public.idempotency_keys SET request_hash"), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void rejectsPreMigrationIncompleteQuote() {
        stubCustomerProfile();
        stubFreshIdempotency();
        stubQuoteRow(true, false, 12.9716, 77.5946, 12.9352, 77.6245);

        ApiException ex = assertThrows(ApiException.class, () -> service.createBooking(validRequest("key-inc-q"), userId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("QUOTE_INCOMPLETE", ex.getErrorCode());
    }

    @Test
    void rejectsExpiredQuote() {
        stubCustomerProfile();
        stubFreshIdempotency();
        stubQuoteRow(false, true, 12.9716, 77.5946, 12.9352, 77.6245);

        ApiException ex = assertThrows(ApiException.class, () -> service.createBooking(validRequest("key-exp-q"), userId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("QUOTE_EXPIRED", ex.getErrorCode());
    }

    @Test
    void rejectsAlreadyConsumedQuote() {
        stubCustomerProfile();
        stubFreshIdempotency();
        stubQuoteRow(false, false, 12.9716, 77.5946, 12.9352, 77.6245);
        when(jdbc.query(contains("FROM public.bookings WHERE price_quote_id"), anyRowMapper(), eq(quoteId)))
                .thenReturn(List.of(UUID.randomUUID()));

        ApiException ex = assertThrows(ApiException.class, () -> service.createBooking(validRequest("key-used-q"), userId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("QUOTE_ALREADY_USED", ex.getErrorCode());
    }

    @Test
    void rejectsBookingWithMismatchedRouteCoordinates() {
        stubCustomerProfile();
        stubFreshIdempotency();
        stubQuoteRow(false, false, 12.9900, 77.5946, 12.9352, 77.6245);
        when(jdbc.query(contains("FROM public.bookings WHERE price_quote_id"), anyRowMapper(), eq(quoteId)))
                .thenReturn(List.of());

        ApiException ex = assertThrows(ApiException.class, () -> service.createBooking(validRequest("key-mismatch"), userId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("QUOTE_ROUTE_MISMATCH", ex.getErrorCode());
    }

    @Test
    void createsRequestedBookingWithReconciledFareBreakdown() {
        stubCustomerProfile();
        stubFreshIdempotency();
        stubQuoteRow(false, false, 12.9716, 77.5946, 12.9352, 77.6245);
        when(jdbc.query(contains("FROM public.bookings WHERE price_quote_id"), anyRowMapper(), eq(quoteId)))
                .thenReturn(List.of());
        stubSuccessfulBookingWrites();

        BookingCreationResult result = service.createBooking(validRequest("key-ok"), userId);

        assertEquals(201, result.httpStatus());
        BookingResponse booking = result.booking();
        assertEquals(bookingId, booking.bookingId());
        assertEquals("REQUESTED", booking.status());
        assertEquals(quoteId, booking.priceQuoteId());
        assertEquals(new BigDecimal("50.40"), booking.quotedAmountInr());
        assertEquals(2, booking.stops().size());
        assertNotNull(booking.fareBreakdown());

        FareBreakdownView fb = booking.fareBreakdown();
        BigDecimal reconciled = fb.baseFareInr()
                .add(fb.distanceFareInr())
                .add(fb.waitingChargeInr())
                .add(fb.surgeChargeInr())
                .add(fb.minimumFareAdjustmentInr())
                .subtract(fb.discountInr())
                .add(fb.taxInr());
        assertEquals(fb.totalInr(), reconciled);
        assertEquals(booking.quotedAmountInr(), fb.totalInr());
    }

    @Test
    void rejectsCustomerCancellationWhenInTransit() {
        stubCustomerProfile();
        when(jdbc.query(contains("SELECT id, status::TEXT"), anyRowMapper(), eq(bookingId), eq(customerProfileId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getString("status")).thenReturn("IN_TRANSIT");
                    return List.of(mapper.mapRow(rs, 0));
                });

        ApiException ex = assertThrows(ApiException.class,
                () -> service.cancelCustomerBooking(bookingId, "Changed mind", userId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("BOOKING_NOT_CANCELLABLE", ex.getErrorCode());
    }

    private void stubCustomerProfile() {
        when(jdbc.query(contains("FROM public.customer_profiles"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(customerProfileId));
    }

    private void stubFreshIdempotency() {
        stubIdempotencyRow("new-hash", null, null, false);
    }

    private void stubIdempotencyRow(String hash, Integer status, String body, boolean expired) {
        when(jdbc.query(contains("FROM public.idempotency_keys"), anyRowMapper(), any()))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getString("request_hash")).thenReturn(hash);
                    when(rs.getObject("response_status")).thenReturn(status);
                    when(rs.getString("response_body")).thenReturn(body);
                    when(rs.getBoolean("expired")).thenReturn(expired);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubQuoteRow(boolean incomplete, boolean expired, double pLat, double pLng, double dLat, double dLng) {
        when(jdbc.query(contains("FROM public.price_quotes pq"), anyRowMapper(), eq(quoteId), eq(customerProfileId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(quoteId);
                    when(rs.getObject("customer_id", UUID.class)).thenReturn(customerProfileId);
                    when(rs.getObject("pricing_rule_id", UUID.class)).thenReturn(ruleId);
                    when(rs.getObject("vehicle_category_id", UUID.class)).thenReturn(categoryId);
                    when(rs.getString("vehicle_category")).thenReturn("SCOOTER");
                    when(rs.getObject("service_zone_id", UUID.class)).thenReturn(incomplete ? null : zoneId);
                    when(rs.getObject("pickup_latitude")).thenReturn(incomplete ? null : pLat);
                    when(rs.getObject("pickup_longitude")).thenReturn(incomplete ? null : pLng);
                    when(rs.getObject("drop_latitude")).thenReturn(incomplete ? null : dLat);
                    when(rs.getObject("drop_longitude")).thenReturn(incomplete ? null : dLng);
                    when(rs.getBigDecimal("distance_km")).thenReturn(new BigDecimal("3.00"));
                    when(rs.getInt("duration_min")).thenReturn(14);
                    when(rs.getBigDecimal("base_fare_inr")).thenReturn(incomplete ? null : new BigDecimal("30.00"));
                    when(rs.getBigDecimal("distance_fare_inr")).thenReturn(incomplete ? null : new BigDecimal("10.00"));
                    when(rs.getBigDecimal("waiting_charge_inr")).thenReturn(new BigDecimal("0.00"));
                    when(rs.getBigDecimal("surge_charge_inr")).thenReturn(incomplete ? null : new BigDecimal("0.00"));
                    when(rs.getBigDecimal("minimum_fare_adjustment_inr")).thenReturn(new BigDecimal("5.00"));
                    when(rs.getBigDecimal("discount_inr")).thenReturn(new BigDecimal("0.00"));
                    when(rs.getBigDecimal("tax_inr")).thenReturn(incomplete ? null : new BigDecimal("5.40"));
                    when(rs.getBigDecimal("estimated_total_inr")).thenReturn(new BigDecimal("50.40"));
                    when(rs.getString("currency")).thenReturn("INR");
                    when(rs.getBoolean("expired")).thenReturn(expired);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubSuccessfulBookingWrites() {
        when(jdbc.queryForObject(contains("INSERT INTO public.bookings"), anyRowMapper(),
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(Instant.parse("2026-12-26T07:05:00Z")));
                    return mapper.mapRow(rs, 0);
                });
        when(jdbc.queryForObject(contains("INSERT INTO public.booking_stops"), eq(UUID.class),
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(UUID.randomUUID(), UUID.randomUUID());
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
