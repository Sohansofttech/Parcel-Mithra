package com.logistics.platform.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.admin.dto.AdminDtos.AdminNotificationDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Reliable operational event dispatcher bridging Customer, Driver, and Admin portals.
 *
 * <p>Design guarantees:
 * <ul>
 *   <li>Persists events to {@code public.operational_events} (when migration {@code 20261231190000}
 *       is applied) using {@code event_key} uniqueness for strict idempotency.</li>
 *   <li>Fans out persisted {@code public.notifications} rows to every distinct {@code SUPER_ADMIN}
 *       user with duplicate protection via {@code (recipient_id, event_key)}.</li>
 *   <li>Pushes real-time SSE events strictly {@code AFTER_COMMIT} so rolled-back transactions
 *       never emit phantom notifications.</li>
 *   <li>Tracks delivery failures for bounded scheduled retry without corrupting core transactions.</li>
 * </ul>
 */
@Service
public class OperationalEventService {

    private static final Logger log = LoggerFactory.getLogger(OperationalEventService.class);
    private static final int MAX_RETRY_ATTEMPTS = 5;
    private static final int RETRY_BATCH_LIMIT = 50;
    private static final ObjectMapper DEFAULT_MAPPER = new ObjectMapper();

    private static final AtomicReference<OperationalEventService> ACTIVE_INSTANCE = new AtomicReference<>();

    private final JdbcTemplate jdbc;
    private final AdminRealtimeHub realtimeHub;
    private final ObjectMapper objectMapper;

    private volatile Boolean hasOutboxTable;
    private volatile Boolean hasExtendedNotifCols;
    private volatile long lastOutboxProbeMs = 0L;
    private volatile long lastNotifColsProbeMs = 0L;

    @Autowired
    public OperationalEventService(
            ObjectProvider<DataSource> dataSourceProvider,
            AdminRealtimeHub realtimeHub,
            ObjectProvider<ObjectMapper> objectMapperProvider
    ) {
        DataSource ds = dataSourceProvider.getIfAvailable();
        this.jdbc = ds != null ? new JdbcTemplate(ds) : null;
        this.realtimeHub = realtimeHub;
        ObjectMapper om = objectMapperProvider.getIfAvailable();
        this.objectMapper = om != null ? om : DEFAULT_MAPPER;
        ACTIVE_INSTANCE.set(this);
    }

    /** Direct constructor for unit tests. */
    OperationalEventService(JdbcTemplate jdbc, AdminRealtimeHub realtimeHub, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.realtimeHub = realtimeHub;
        this.objectMapper = objectMapper != null ? objectMapper : DEFAULT_MAPPER;
    }

    /**
     * Static convenience bridge for existing JdbcTemplate-backed services without changing their
     * public constructor signatures. Safe no-op if the database is unconfigured.
     */
    public static void emit(JdbcTemplate callerJdbc, OperationalEventRequest event) {
        OperationalEventService active = ACTIVE_INSTANCE.get();
        if (active != null && (active.jdbc != null || callerJdbc != null)) {
            JdbcTemplate target = callerJdbc != null ? callerJdbc : active.jdbc;
            active.recordAndDispatchWith(target, event);
            return;
        }
        if (callerJdbc != null) {
            // Standalone/test context without full Spring container: still insert cleanly
            try {
                emitLegacyDirect(callerJdbc, event);
            } catch (Exception ex) {
                log.debug("Standalone operational event emission skipped for {}: {}", event.eventType(), ex.getMessage());
            }
        }
    }

    /** Convenience overload for JPA-backed services (uses the Spring-managed JdbcTemplate). */
    public static void emit(OperationalEventRequest event) {
        OperationalEventService active = ACTIVE_INSTANCE.get();
        if (active != null && active.jdbc != null) {
            active.recordAndDispatchWith(active.jdbc, event);
        }
    }

    public boolean recordAndDispatch(OperationalEventRequest event) {
        if (jdbc == null) {
            return false;
        }
        return recordAndDispatchWith(jdbc, event);
    }

    boolean recordAndDispatchWith(JdbcTemplate targetJdbc, OperationalEventRequest event) {
        if (targetJdbc == null || event == null) {
            return false;
        }
        boolean outboxAvailable = isOutboxTableAvailable(targetJdbc);
        boolean extNotifAvailable = isExtendedNotificationColsAvailable(targetJdbc);
        UUID eventId = null;

        try {
            if (outboxAvailable) {
                List<UUID> inserted = targetJdbc.query(
                        "INSERT INTO public.operational_events (" +
                        "event_key, event_type, category, severity, actor_user_id, actor_role, " +
                        "booking_id, resource_type, resource_id, title, description, action_url, metadata, delivery_status" +
                        ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::JSONB, 'PENDING') " +
                        "ON CONFLICT (event_key) DO NOTHING RETURNING id",
                        (rs, i) -> rs.getObject(1, UUID.class),
                        truncate(event.eventKey(), 160),
                        truncate(event.eventType(), 80),
                        event.category().name(),
                        event.severity(),
                        event.actorUserId(),
                        truncate(event.actorRole(), 32),
                        event.bookingId(),
                        truncate(event.resourceType(), 40),
                        event.resourceId(),
                        event.title(),
                        event.description(),
                        event.actionUrl(),
                        toJson(event.metadata())
                );
                if (inserted.isEmpty()) {
                    // Duplicate event_key already persisted — idempotent skip
                    return false;
                }
                eventId = inserted.getFirst();
            }

            List<UUID> adminIds = findSuperAdminUserIds(targetJdbc);
            String metadataJson = toJson(event.metadata());

            for (UUID adminId : adminIds) {
                AdminNotificationDto pushed = insertNotificationForAdmin(
                        targetJdbc, adminId, event, extNotifAvailable, metadataJson
                );
                if (pushed != null && realtimeHub != null) {
                    AdminNotificationDto finalDto = pushed;
                    runAfterCommit(() -> realtimeHub.publishToAdmin(adminId, "notification", finalDto));
                }
            }

            if (outboxAvailable && eventId != null) {
                targetJdbc.update(
                        "UPDATE public.operational_events SET delivery_status = 'DELIVERED', " +
                        "delivery_attempts = delivery_attempts + 1, delivered_at = NOW(), last_error = NULL " +
                        "WHERE id = ?",
                        eventId
                );
            }

            if (realtimeHub != null) {
                String cat = event.category().name();
                String type = event.eventType();
                runAfterCommit(() -> realtimeHub.broadcastDashboardRefresh(cat, type));
            }
            return true;
        } catch (Exception ex) {
            log.warn("Operational event delivery failed (eventType={}, eventKey={}): {}",
                    event.eventType(), event.eventKey(), ex.getMessage());
            if (outboxAvailable && eventId != null) {
                try {
                    targetJdbc.update(
                            "UPDATE public.operational_events SET delivery_status = 'FAILED', " +
                            "delivery_attempts = delivery_attempts + 1, last_error = ? WHERE id = ?",
                            truncate(ex.getMessage(), 500), eventId
                    );
                } catch (Exception updateEx) {
                    log.debug("Could not record failure state for event {}", eventId);
                }
            }
            return false;
        }
    }

    /**
     * Bounded retry job for any events stuck in PENDING or FAILED state in the outbox.
     */
    public int retryPendingEvents() {
        if (jdbc == null || !isOutboxTableAvailable(jdbc)) {
            return 0;
        }
        boolean extNotifAvailable = isExtendedNotificationColsAvailable(jdbc);
        List<OutboxRow> pending = jdbc.query(
                "SELECT id, event_key, event_type, category, severity, actor_user_id, actor_role, " +
                "booking_id, resource_type, resource_id, title, description, action_url, metadata::TEXT AS metadata_json " +
                "FROM public.operational_events " +
                "WHERE delivery_status IN ('PENDING', 'FAILED') AND delivery_attempts < ? " +
                "ORDER BY created_at ASC LIMIT ?",
                (rs, i) -> new OutboxRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("event_key"),
                        rs.getString("event_type"),
                        rs.getString("category"),
                        rs.getString("severity"),
                        rs.getObject("actor_user_id", UUID.class),
                        rs.getString("actor_role"),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("resource_type"),
                        rs.getObject("resource_id", UUID.class),
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getString("action_url"),
                        rs.getString("metadata_json")
                ),
                MAX_RETRY_ATTEMPTS,
                RETRY_BATCH_LIMIT
        );

        if (pending.isEmpty()) {
            return 0;
        }

        List<UUID> adminIds = findSuperAdminUserIds(jdbc);
        int retriedSuccess = 0;
        for (OutboxRow row : pending) {
            try {
                OperationalEventRequest req = new OperationalEventRequest(
                        row.eventKey(),
                        row.eventType(),
                        AdminEventCategory.valueOf(AdminEventCategory.normalize(row.category())),
                        row.severity(),
                        row.actorUserId(),
                        row.actorRole(),
                        row.bookingId(),
                        row.resourceType(),
                        row.resourceId(),
                        row.title(),
                        row.description(),
                        row.actionUrl(),
                        Map.of()
                );
                String metaJson = (row.metadataJson() != null && !row.metadataJson().isBlank())
                        ? row.metadataJson() : "{}";
                for (UUID adminId : adminIds) {
                    AdminNotificationDto pushed = insertNotificationForAdmin(
                            jdbc, adminId, req, extNotifAvailable, metaJson
                    );
                    if (pushed != null && realtimeHub != null) {
                        realtimeHub.publishToAdmin(adminId, "notification", pushed);
                    }
                }
                jdbc.update(
                        "UPDATE public.operational_events SET delivery_status = 'DELIVERED', " +
                        "delivery_attempts = delivery_attempts + 1, delivered_at = NOW(), last_error = NULL " +
                        "WHERE id = ?",
                        row.id()
                );
                if (realtimeHub != null) {
                    realtimeHub.broadcastDashboardRefresh(req.category().name(), req.eventType());
                }
                retriedSuccess++;
            } catch (Exception ex) {
                jdbc.update(
                        "UPDATE public.operational_events SET delivery_status = 'FAILED', " +
                        "delivery_attempts = delivery_attempts + 1, last_error = ? WHERE id = ?",
                        truncate(ex.getMessage(), 500), row.id()
                );
            }
        }
        return retriedSuccess;
    }

    private AdminNotificationDto insertNotificationForAdmin(
            JdbcTemplate targetJdbc,
            UUID adminId,
            OperationalEventRequest event,
            boolean extCols,
            String metadataJson
    ) {
        if (extCols) {
            List<AdminNotificationDto> rows = targetJdbc.query(
                    "INSERT INTO public.notifications (" +
                    "recipient_id, booking_id, channel, category, title, body, metadata, " +
                    "event_key, resource_type, resource_id, severity, action_url" +
                    ") VALUES (?, ?, 'IN_APP', ?, ?, ?, ?::JSONB, ?, ?, ?, ?, ?) " +
                    "ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING " +
                    "RETURNING id, booking_id, channel, category, title, body, is_read, read_at, " +
                    "resource_type, resource_id, severity, action_url, event_key, created_at",
                    (rs, i) -> new AdminNotificationDto(
                            rs.getObject("id", UUID.class),
                            rs.getString("channel"),
                            rs.getString("category"),
                            rs.getString("title"),
                            rs.getString("body"),
                            rs.getBoolean("is_read"),
                            toInstant(rs.getTimestamp("read_at")),
                            toInstant(rs.getTimestamp("created_at")),
                            rs.getObject("booking_id", UUID.class),
                            rs.getString("resource_type"),
                            rs.getObject("resource_id", UUID.class),
                            rs.getString("severity"),
                            rs.getString("action_url"),
                            rs.getString("event_key")
                    ),
                    adminId,
                    event.bookingId(),
                    event.category().name(),
                    event.title(),
                    event.description(),
                    metadataJson,
                    truncate(event.eventKey(), 160),
                    truncate(event.resourceType(), 40),
                    event.resourceId(),
                    event.severity(),
                    event.actionUrl()
            );
            return rows.isEmpty() ? null : rows.getFirst();
        }

        // Legacy fallback when migration 20261231190000 is not yet applied
        List<AdminNotificationDto> rows = targetJdbc.query(
                "INSERT INTO public.notifications (recipient_id, booking_id, channel, category, title, body) " +
                "VALUES (?, ?, 'IN_APP', ?, ?, ?) " +
                "RETURNING id, booking_id, channel, category, title, body, is_read, read_at, created_at",
                (rs, i) -> new AdminNotificationDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("channel"),
                        rs.getString("category"),
                        rs.getString("title"),
                        rs.getString("body"),
                        rs.getBoolean("is_read"),
                        toInstant(rs.getTimestamp("read_at")),
                        toInstant(rs.getTimestamp("created_at")),
                        rs.getObject("booking_id", UUID.class),
                        event.resourceType(),
                        event.resourceId(),
                        event.severity(),
                        event.actionUrl(),
                        event.eventKey()
                ),
                adminId,
                event.bookingId(),
                event.category().name(),
                event.title(),
                event.description()
        );
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private static void emitLegacyDirect(JdbcTemplate callerJdbc, OperationalEventRequest event) {
        List<UUID> adminIds = findSuperAdminUserIds(callerJdbc);
        for (UUID adminId : adminIds) {
            callerJdbc.update(
                    "INSERT INTO public.notifications (recipient_id, booking_id, channel, category, title, body) " +
                    "VALUES (?, ?, 'IN_APP', ?, ?, ?)",
                    adminId, event.bookingId(), event.category().name(), event.title(), event.description()
            );
        }
    }

    private static List<UUID> findSuperAdminUserIds(JdbcTemplate targetJdbc) {
        return targetJdbc.query(
                "SELECT DISTINCT user_id FROM public.user_roles WHERE role = 'SUPER_ADMIN'::public.app_role",
                (rs, i) -> rs.getObject(1, UUID.class)
        );
    }

    private boolean isOutboxTableAvailable(JdbcTemplate targetJdbc) {
        Boolean cached = hasOutboxTable;
        long now = System.currentTimeMillis();
        if (cached != null && (cached || now - lastOutboxProbeMs < 60_000L)) {
            return cached;
        }
        try {
            Boolean exists = targetJdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM information_schema.tables " +
                    "WHERE table_schema = 'public' AND table_name = 'operational_events')",
                    Boolean.class
            );
            boolean val = Boolean.TRUE.equals(exists);
            hasOutboxTable = val;
            lastOutboxProbeMs = now;
            return val;
        } catch (Exception ex) {
            hasOutboxTable = false;
            lastOutboxProbeMs = now;
            return false;
        }
    }

    private boolean isExtendedNotificationColsAvailable(JdbcTemplate targetJdbc) {
        Boolean cached = hasExtendedNotifCols;
        long now = System.currentTimeMillis();
        if (cached != null && (cached || now - lastNotifColsProbeMs < 60_000L)) {
            return cached;
        }
        try {
            Boolean exists = targetJdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM information_schema.columns " +
                    "WHERE table_schema = 'public' AND table_name = 'notifications' AND column_name = 'event_key')",
                    Boolean.class
            );
            boolean val = Boolean.TRUE.equals(exists);
            hasExtendedNotifCols = val;
            lastNotifColsProbeMs = now;
            return val;
        } catch (Exception ex) {
            hasExtendedNotifCols = false;
            lastNotifColsProbeMs = now;
            return false;
        }
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private String toJson(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private record OutboxRow(
            UUID id,
            String eventKey,
            String eventType,
            String category,
            String severity,
            UUID actorUserId,
            String actorRole,
            UUID bookingId,
            String resourceType,
            UUID resourceId,
            String title,
            String description,
            String actionUrl,
            String metadataJson
    ) {
    }
}
