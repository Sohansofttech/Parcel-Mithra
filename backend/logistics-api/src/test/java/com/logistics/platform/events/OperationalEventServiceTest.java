package com.logistics.platform.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.admin.dto.AdminDtos.AdminNotificationDto;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OperationalEventServiceTest {

    @Test
    void categoryNormalizationMapsAllCanonicalAndLegacyAliases() {
        assertEquals("BOOKINGS", AdminEventCategory.normalize("booking"));
        assertEquals("BOOKINGS", AdminEventCategory.normalize("BOOKINGS"));
        assertEquals("CUSTOMERS", AdminEventCategory.normalize("CUSTOMER"));
        assertEquals("DRIVERS", AdminEventCategory.normalize("driver"));
        assertEquals("KYC", AdminEventCategory.normalize("kyc"));
        assertEquals("VEHICLES", AdminEventCategory.normalize("vehicle"));
        assertEquals("PAYMENTS", AdminEventCategory.normalize("PAYMENT"));
        assertEquals("COD", AdminEventCategory.normalize("cod"));
        assertEquals("PAYOUTS", AdminEventCategory.normalize("payout"));
        assertEquals("SUPPORT", AdminEventCategory.normalize("support"));
        assertEquals("SYSTEM_ALERTS", AdminEventCategory.normalize("SYSTEM"));
        assertEquals("SYSTEM_ALERTS", AdminEventCategory.normalize("SECURITY"));
        assertEquals("SYSTEM_ALERTS", AdminEventCategory.normalize("unknown_xyz"));
    }

    @Test
    void actionUrlRejectsExternalAndJavascriptUrls() {
        OperationalEventRequest bad1 = new OperationalEventRequest(
                "k1", "E1", AdminEventCategory.BOOKINGS, "INFO",
                null, "SYSTEM", null, "BOOKING", null,
                "Title", "Desc", "https://evil.example/phish", Map.of()
        );
        OperationalEventRequest bad2 = new OperationalEventRequest(
                "k2", "E2", AdminEventCategory.BOOKINGS, "INFO",
                null, "SYSTEM", null, "BOOKING", null,
                "Title", "Desc", "javascript:alert(1)", Map.of()
        );
        OperationalEventRequest good = new OperationalEventRequest(
                "k3", "E3", AdminEventCategory.BOOKINGS, "WARNING",
                null, "CUSTOMER", null, "BOOKING", null,
                "Title", "Desc", "/super-admin/bookings", Map.of()
        );
        assertNull(bad1.actionUrl());
        assertNull(bad2.actionUrl());
        assertEquals("/super-admin/bookings", good.actionUrl());
        assertEquals("WARNING", good.severity());
    }

    @Test
    @SuppressWarnings("unchecked")
    void recordAndDispatchPersistsOutboxNotifiesAllAdminsAndPushesSse() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AdminRealtimeHub hub = mock(AdminRealtimeHub.class);
        OperationalEventService service = new OperationalEventService(jdbc, hub, new ObjectMapper());

        UUID eventId = UUID.randomUUID();
        UUID admin1 = UUID.randomUUID();
        UUID admin2 = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID notifId = UUID.randomUUID();

        when(jdbc.queryForObject(contains("table_name = 'operational_events'"), eq(Boolean.class))).thenReturn(true);
        when(jdbc.queryForObject(contains("column_name = 'event_key'"), eq(Boolean.class))).thenReturn(true);
        when(jdbc.query(contains("INSERT INTO public.operational_events"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of(eventId));
        when(jdbc.query(contains("FROM public.user_roles WHERE role = 'SUPER_ADMIN'"), any(RowMapper.class)))
                .thenReturn(List.of(admin1, admin2));

        AdminNotificationDto stubDto = new AdminNotificationDto(
                notifId, "IN_APP", "BOOKINGS", "New Booking", "Customer placed booking",
                false, null, Instant.now(), bookingId, "BOOKING", bookingId, "INFO",
                "/super-admin/bookings", "booking:created:" + bookingId
        );
        when(jdbc.query(contains("INSERT INTO public.notifications"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of(stubDto));

        OperationalEventRequest req = OperationalEventRequest.info(
                "booking:created:" + bookingId, "BOOKING_CREATED", AdminEventCategory.BOOKINGS,
                UUID.randomUUID(), "CUSTOMER", bookingId, "BOOKING", bookingId,
                "New Booking", "Customer placed booking", "/super-admin/bookings", Map.of("k", "v")
        );

        assertTrue(service.recordAndDispatch(req));
        verify(hub).publishToAdmin(eq(admin1), eq("notification"), eq(stubDto));
        verify(hub).publishToAdmin(eq(admin2), eq("notification"), eq(stubDto));
        verify(hub).broadcastDashboardRefresh("BOOKINGS", "BOOKING_CREATED");
        verify(jdbc).update(contains("SET delivery_status = 'DELIVERED'"), eq(eventId));
    }

    @Test
    @SuppressWarnings("unchecked")
    void duplicateEventKeyIsIdempotentlySkippedWithoutDuplicateNotifications() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AdminRealtimeHub hub = mock(AdminRealtimeHub.class);
        OperationalEventService service = new OperationalEventService(jdbc, hub, new ObjectMapper());

        UUID bookingId = UUID.randomUUID();
        when(jdbc.queryForObject(contains("table_name = 'operational_events'"), eq(Boolean.class))).thenReturn(true);
        when(jdbc.queryForObject(contains("column_name = 'event_key'"), eq(Boolean.class))).thenReturn(true);
        when(jdbc.query(contains("INSERT INTO public.operational_events"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of()); // ON CONFLICT DO NOTHING returned no row

        OperationalEventRequest req = OperationalEventRequest.info(
                "booking:created:" + bookingId, "BOOKING_CREATED", AdminEventCategory.BOOKINGS,
                UUID.randomUUID(), "CUSTOMER", bookingId, "BOOKING", bookingId,
                "New Booking", "Customer placed booking", "/super-admin/bookings", Map.of()
        );

        assertFalse(service.recordAndDispatch(req));
        verifyNoInteractions(hub);
        verify(jdbc, never()).query(contains("INSERT INTO public.notifications"), any(RowMapper.class), any(Object[].class));
    }

    @Test
    void adminRealtimeHubManagesSubscriptionsAndCleanup() {
        AdminRealtimeHub hub = new AdminRealtimeHub();
        UUID adminId = UUID.randomUUID();

        SseEmitter emitter = hub.subscribe(adminId);
        assertNotNull(emitter);
        assertEquals(1, hub.connectedAdminCount());

        hub.publishToAdmin(adminId, "notification", Map.of("title", "Test"));
        hub.broadcastDashboardRefresh("BOOKINGS", "BOOKING_CREATED");
        hub.sendHeartbeat();

        emitter.complete();
        assertTrue(hub.connectedAdminCount() <= 1);
    }
}
