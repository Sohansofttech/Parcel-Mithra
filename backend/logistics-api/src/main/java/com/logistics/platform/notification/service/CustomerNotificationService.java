package com.logistics.platform.notification.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.common.response.PageResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Customer notification service reusing the canonical {@code public.notifications} table.
 * Strictly scopes all reads and read-state updates to the authenticated {@code recipient_id}.
 */
@Service
public class CustomerNotificationService {

    @FunctionalInterface
    public interface PushDispatcher {
        void dispatch(UUID recipientId, UUID bookingId, String category, String title, String body);
    }

    private static volatile PushDispatcher pushDispatcher;

    public static void registerPushDispatcher(PushDispatcher dispatcher) {
        pushDispatcher = dispatcher;
    }

    private final JdbcTemplate jdbc;

    @Autowired
    public CustomerNotificationService(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource ds = dataSourceProvider.getIfAvailable();
        this.jdbc = ds != null ? new JdbcTemplate(ds) : null;
    }

    public CustomerNotificationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record NotificationItemDto(
            UUID id,
            UUID bookingId,
            String channel,
            String category,
            String title,
            String body,
            boolean read,
            Instant readAt,
            Instant createdAt
    ) {
    }

    public record UnreadCountDto(long unreadCount) {
    }

    public record MarkAllReadResponse(int updatedCount) {
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationItemDto> listForUser(UUID userId, boolean unreadOnly, int page, int size) {
        requireDatabase();
        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? 20 : Math.min(size, 50);
        String where = unreadOnly ? "WHERE recipient_id = ? AND is_read = FALSE" : "WHERE recipient_id = ?";

        Long totalObj = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.notifications " + where,
                Long.class,
                userId
        );
        long total = totalObj != null ? totalObj : 0L;

        List<NotificationItemDto> items = jdbc.query(
                "SELECT id, booking_id, channel, category, title, body, is_read, read_at, created_at " +
                        "FROM public.notifications " + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, i) -> new NotificationItemDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("channel"),
                        rs.getString("category"),
                        rs.getString("title"),
                        rs.getString("body"),
                        rs.getBoolean("is_read"),
                        toInstant(rs.getTimestamp("read_at")),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                userId, safeSize, safePage * safeSize
        );
        int totalPages = safeSize > 0 ? (int) Math.ceil((double) total / safeSize) : 0;
        return new PageResponse<>(items, safePage, safeSize, total, totalPages, safePage + 1 < totalPages, safePage > 0);
    }

    @Transactional(readOnly = true)
    public UnreadCountDto countUnread(UUID userId) {
        requireDatabase();
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.notifications WHERE recipient_id = ? AND is_read = FALSE",
                Long.class,
                userId
        );
        return new UnreadCountDto(count != null ? count : 0L);
    }

    @Transactional
    public NotificationItemDto markAsRead(UUID userId, UUID notificationId) {
        requireDatabase();
        int updated = jdbc.update(
                "UPDATE public.notifications SET is_read = TRUE, read_at = COALESCE(read_at, NOW()) " +
                        "WHERE id = ? AND recipient_id = ?",
                notificationId, userId
        );
        if (updated == 0) {
            throw new ResourceNotFoundException("Notification not found: " + notificationId);
        }
        return jdbc.queryForObject(
                "SELECT id, booking_id, channel, category, title, body, is_read, read_at, created_at " +
                        "FROM public.notifications WHERE id = ? AND recipient_id = ?",
                (rs, i) -> new NotificationItemDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("channel"),
                        rs.getString("category"),
                        rs.getString("title"),
                        rs.getString("body"),
                        rs.getBoolean("is_read"),
                        toInstant(rs.getTimestamp("read_at")),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                notificationId, userId
        );
    }

    @Transactional
    public MarkAllReadResponse markAllAsRead(UUID userId) {
        requireDatabase();
        int updated = jdbc.update(
                "UPDATE public.notifications SET is_read = TRUE, read_at = COALESCE(read_at, NOW()) " +
                        "WHERE recipient_id = ? AND is_read = FALSE",
                userId
        );
        return new MarkAllReadResponse(updated);
    }

    public static void insertInApp(
            JdbcTemplate jdbc,
            UUID recipientId,
            UUID bookingId,
            String category,
            String title,
            String body
    ) {
        if (jdbc == null || recipientId == null) {
            return;
        }
        jdbc.update(
                "INSERT INTO public.notifications (recipient_id, booking_id, channel, category, title, body) " +
                        "VALUES (?, ?, 'IN_APP', ?, ?, ?)",
                recipientId, bookingId, category, title, body
        );
        PushDispatcher dispatcher = pushDispatcher;
        if (dispatcher != null) {
            try {
                dispatcher.dispatch(recipientId, bookingId, category, title, body);
            } catch (Exception ignored) {
                // Web Push delivery must never fail the primary booking/payment transaction.
            }
        }
    }

    public static void notifySuperAdmins(
            JdbcTemplate jdbc,
            UUID bookingId,
            String category,
            String title,
            String body
    ) {
        if (jdbc == null) {
            return;
        }
        List<UUID> adminIds = jdbc.query(
                "SELECT DISTINCT user_id FROM public.user_roles WHERE role = 'SUPER_ADMIN'::public.app_role",
                (rs, i) -> rs.getObject(1, UUID.class)
        );
        for (UUID adminId : adminIds) {
            insertInApp(jdbc, adminId, bookingId, category, title, body);
        }
    }

    private void requireDatabase() {
        if (jdbc == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DATABASE_UNAVAILABLE",
                    "Notifications require a database connection.");
        }
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }
}
