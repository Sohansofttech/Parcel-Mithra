package com.logistics.platform;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest.DriverLocationAckDto;
import com.logistics.platform.tracking.service.PostgresDriverTrackingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PostgresDriverTrackingServiceTest {

    private JdbcTemplate jdbc;
    private PostgresDriverTrackingService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private final UUID otherDriverId = UUID.randomUUID();
    private final UUID bookingId = UUID.randomUUID();
    private final UUID locationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        service = new PostgresDriverTrackingService(jdbc);
    }

    @Test
    void rejectsCrossDriverLocationUpdateWith403() {
        stubDriverLookup();
        stubBookingLookup(otherDriverId, "IN_TRANSIT");

        ApiException ex = assertThrows(ApiException.class, () ->
                service.recordDriverLocation(userId, validRequest()));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("TRIP_OWNERSHIP_FORBIDDEN", ex.getErrorCode());
    }

    @Test
    void rejectsLocationUpdateWhenTripNotActiveWith409() {
        stubDriverLookup();
        stubBookingLookup(driverId, "COMPLETED");

        ApiException ex = assertThrows(ApiException.class, () ->
                service.recordDriverLocation(userId, validRequest()));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("TRIP_NOT_ACTIVE", ex.getErrorCode());
    }

    @Test
    void insertsLocationPointForOwnedActiveTrip() throws Exception {
        stubDriverLookup();
        stubBookingLookup(driverId, "IN_TRANSIT");
        Instant now = Instant.parse("2026-12-28T07:40:00Z");

        when(jdbc.queryForObject(
                contains("INSERT INTO public.trip_locations"),
                anyRowMapper(),
                eq(bookingId),
                eq(driverId),
                eq(12.9716),
                eq(77.5946),
                eq(new BigDecimal("90.0")),
                eq(new BigDecimal("25.0")),
                eq(new BigDecimal("10.0"))
        )).thenAnswer(inv -> {
            RowMapper<?> mapper = inv.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.getObject("id", UUID.class)).thenReturn(locationId);
            when(rs.getTimestamp("recorded_at")).thenReturn(Timestamp.from(now));
            return mapper.mapRow(rs, 0);
        });

        DriverLocationAckDto ack = service.recordDriverLocation(userId, validRequest());

        assertEquals(locationId, ack.id());
        assertEquals(bookingId, ack.bookingId());
        assertEquals(now, ack.recordedAt());
    }

    private DriverLocationUpdateRequest validRequest() {
        return new DriverLocationUpdateRequest(
                bookingId,
                12.9716,
                77.5946,
                new BigDecimal("90.0"),
                new BigDecimal("25.0"),
                new BigDecimal("10.0")
        );
    }

    private void stubDriverLookup() {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(driverId));
    }

    private void stubBookingLookup(UUID ownerDriverId, String status) {
        when(jdbc.query(contains("SELECT driver_id, status::TEXT AS status FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(ownerDriverId);
                    when(rs.getString("status")).thenReturn(status);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
