package com.logistics.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.CreateSupportTicketRequest;
import com.logistics.platform.driver.dto.DriverEarningEntryDto;
import com.logistics.platform.driver.dto.DriverEarningsSummaryDto;
import com.logistics.platform.driver.dto.DriverNotificationDto;
import com.logistics.platform.driver.dto.DriverSupportTicketDto;
import com.logistics.platform.driver.service.PostgresDriverEarningsService;
import com.logistics.platform.driver.service.PostgresDriverNotificationService;
import com.logistics.platform.driver.service.PostgresDriverSupportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PostgresDriverEarningsNotificationSupportServiceTest {

    private JdbcTemplate jdbc;
    private ObjectMapper objectMapper;
    private PostgresDriverEarningsService earningsService;
    private PostgresDriverNotificationService notificationService;
    private PostgresDriverSupportService supportService;

    private final UUID userId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private final UUID otherDriverId = UUID.randomUUID();
    private final UUID bookingId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        earningsService = new PostgresDriverEarningsService(jdbc);
        notificationService = new PostgresDriverNotificationService(jdbc, objectMapper);
        supportService = new PostgresDriverSupportService(jdbc);
    }

    @Test
    void periodCutoffComputesExpectedTimeWindows() {
        Instant now = Instant.parse("2026-12-28T12:00:00Z");
        assertEquals(now.minus(Duration.ofHours(24)), PostgresDriverEarningsService.periodCutoff("today", now));
        assertEquals(now.minus(Duration.ofDays(7)), PostgresDriverEarningsService.periodCutoff("week", now));
        assertEquals(now.minus(Duration.ofDays(30)), PostgresDriverEarningsService.periodCutoff("month", now));
        assertNull(PostgresDriverEarningsService.periodCutoff("all", now));

        ApiException badPeriod = assertThrows(ApiException.class, () ->
                PostgresDriverEarningsService.normalizePeriod("year"));
        assertEquals(HttpStatus.BAD_REQUEST, badPeriod.getStatus());
        assertEquals("INVALID_PERIOD", badPeriod.getErrorCode());
    }

    @Test
    void summarizeLedgerComputesAccurateInrTotalsAndSettledSplit() {
        Instant settled = Instant.parse("2026-12-23T20:00:00Z");
        Instant created = Instant.parse("2026-12-23T14:23:00Z");
        List<DriverEarningEntryDto> entries = List.of(
                new DriverEarningEntryDto(UUID.randomUUID(), driverId, bookingId, "PM-8790", "TRIP_PAYOUT", new BigDecimal("245.00"), "INR", "Fare", null, created),
                new DriverEarningEntryDto(UUID.randomUUID(), driverId, bookingId, "PM-8790", "PLATFORM_COMMISSION", new BigDecimal("-36.75"), "INR", "Comm", null, created),
                new DriverEarningEntryDto(UUID.randomUUID(), driverId, null, null, "BONUS", new BigDecimal("150.00"), "INR", "Peak bonus", settled, created),
                new DriverEarningEntryDto(UUID.randomUUID(), driverId, null, null, "PENALTY", new BigDecimal("-20.00"), "INR", "Late penalty", settled, created),
                new DriverEarningEntryDto(UUID.randomUUID(), driverId, null, null, "WITHDRAWAL", new BigDecimal("-100.00"), "INR", "Payout", settled, created)
        );

        DriverEarningsSummaryDto summary = PostgresDriverEarningsService.summarizeLedger(
                entries,
                new BigDecimal("185.00"),
                new BigDecimal("1500.00"),
                false
        );

        assertEquals(new BigDecimal("245.00"), summary.grossTripPayoutsInr());
        assertEquals(new BigDecimal("-36.75"), summary.platformCommissionInr());
        assertEquals(new BigDecimal("150.00"), summary.bonusesAndAdjustmentsInr());
        assertEquals(new BigDecimal("-20.00"), summary.penaltiesInr());
        assertEquals(new BigDecimal("-100.00"), summary.withdrawalsInr());
        assertEquals(new BigDecimal("338.25"), summary.netEarningsInr());
        assertEquals(new BigDecimal("130.00"), summary.settledInr());
        assertEquals(new BigDecimal("208.25"), summary.pendingSettlementInr());
        assertEquals(5, summary.entryCount());
        assertEquals(new BigDecimal("185.00"), summary.cashDueInr());
    }

    @Test
    void markNotificationAsReadThrows404WhenOwnedByAnotherUser() {
        UUID notifId = UUID.randomUUID();
        when(jdbc.update(contains("UPDATE public.notifications"), eq(notifId), eq(userId))).thenReturn(0);

        assertThrows(ResourceNotFoundException.class, () -> notificationService.markAsRead(userId, notifId));
    }

    @Test
    void markNotificationAsReadReturnsUpdatedNotificationForOwner() throws Exception {
        UUID notifId = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-28T07:50:00Z");

        when(jdbc.update(contains("UPDATE public.notifications"), eq(notifId), eq(userId))).thenReturn(1);
        when(jdbc.query(contains("FROM public.notifications WHERE id = ? AND recipient_id = ?"), anyRowMapper(), eq(notifId), eq(userId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(notifId);
                    when(rs.getObject("recipient_id", UUID.class)).thenReturn(userId);
                    when(rs.getObject("booking_id", UUID.class)).thenReturn(bookingId);
                    when(rs.getString("channel")).thenReturn("IN_APP");
                    when(rs.getString("category")).thenReturn("DISPATCH");
                    when(rs.getString("title")).thenReturn("New Offer");
                    when(rs.getString("body")).thenReturn("Indiranagar to Koramangala");
                    when(rs.getString("metadata_json")).thenReturn("{\"offerId\":\"123\"}");
                    when(rs.getBoolean("is_read")).thenReturn(true);
                    when(rs.getTimestamp("read_at")).thenReturn(Timestamp.from(now));
                    when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(now.minusSeconds(60)));
                    return List.of(mapper.mapRow(rs, 0));
                });

        DriverNotificationDto dto = notificationService.markAsRead(userId, notifId);

        assertTrue(dto.isRead());
        assertEquals(now, dto.readAt());
        assertEquals("123", dto.metadataJson().get("offerId"));
    }

    @Test
    void createSupportTicketRejectsForeignBookingAndCreatesValidTicket() {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(driverId));

        when(jdbc.query(contains("SELECT id, driver_id FROM public.bookings WHERE booking_number = ?"), anyRowMapper(), eq("PM-FOREIGN")))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(otherDriverId);
                    return List.of(mapper.mapRow(rs, 0));
                });

        ApiException ownershipEx = assertThrows(ApiException.class, () ->
                supportService.createTicket(userId, new CreateSupportTicketRequest(
                        "PAYOUT_OR_CASH", "PM-FOREIGN", "Cash dispute", "Incorrect COD deduction on trip."
                )));
        assertEquals(HttpStatus.FORBIDDEN, ownershipEx.getStatus());
        assertEquals("TRIP_OWNERSHIP_FORBIDDEN", ownershipEx.getErrorCode());

        UUID ticketId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-28T08:00:00Z");
        when(jdbc.query(contains("SELECT id, driver_id FROM public.bookings WHERE booking_number = ?"), anyRowMapper(), eq("PM-BLR-8754")))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(driverId);
                    return List.of(mapper.mapRow(rs, 0));
                });
        when(jdbc.queryForObject(contains("INSERT INTO public.support_tickets"), anyRowMapper(),
                anyString(), eq(userId), eq(bookingId), eq("PAYOUT_OR_CASH"), eq("Weekly payout"), eq("Confirming NEFT payout reference.")))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(ticketId);
                    when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(createdAt));
                    return mapper.mapRow(rs, 0);
                });

        DriverSupportTicketDto ticket = supportService.createTicket(userId, new CreateSupportTicketRequest(
                "PAYOUT_OR_CASH", "PM-BLR-8754", "Weekly payout", "Confirming NEFT payout reference."
        ));

        assertEquals(ticketId, ticket.id());
        assertNotNull(ticket.ticketNumber());
        assertTrue(ticket.ticketNumber().startsWith("PM-TKT-"));
        assertEquals("OPEN", ticket.status());
        assertEquals("MEDIUM", ticket.priority());
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
