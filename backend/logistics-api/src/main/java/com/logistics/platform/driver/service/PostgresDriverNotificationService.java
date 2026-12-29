package com.logistics.platform.driver.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.DriverNotificationDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * PostgreSQL-backed notification reader and read-state updater strictly scoped to {@code recipient_id}.
 */
public class PostgresDriverNotificationService implements DriverNotificationService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public PostgresDriverNotificationService(DataSource dataSource, ObjectMapper objectMapper) {
        this(new JdbcTemplate(dataSource), objectMapper);
    }

    public PostgresDriverNotificationService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DriverNotificationDto> listNotifications(UUID authenticatedUserId) {
        return jdbc.query(
                "SELECT id, recipient_id, booking_id, channel, category, title, body, " +
                        "metadata::TEXT AS metadata_json, is_read, read_at, created_at " +
                        "FROM public.notifications WHERE recipient_id = ? ORDER BY created_at DESC",
                this::mapNotification,
                authenticatedUserId
        );
    }

    @Override
    @Transactional
    public DriverNotificationDto markAsRead(UUID authenticatedUserId, UUID notificationId) {
        int updated = jdbc.update(
                "UPDATE public.notifications SET is_read = TRUE, read_at = COALESCE(read_at, NOW()) " +
                        "WHERE id = ? AND recipient_id = ?",
                notificationId,
                authenticatedUserId
        );
        if (updated == 0) {
            throw new ResourceNotFoundException("Notification not found: " + notificationId);
        }

        List<DriverNotificationDto> rows = jdbc.query(
                "SELECT id, recipient_id, booking_id, channel, category, title, body, " +
                        "metadata::TEXT AS metadata_json, is_read, read_at, created_at " +
                        "FROM public.notifications WHERE id = ? AND recipient_id = ?",
                this::mapNotification,
                notificationId,
                authenticatedUserId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Notification not found: " + notificationId);
        }
        return rows.getFirst();
    }

    private DriverNotificationDto mapNotification(ResultSet rs, int rowNum) throws SQLException {
        return new DriverNotificationDto(
                rs.getObject("id", UUID.class),
                rs.getObject("recipient_id", UUID.class),
                rs.getObject("booking_id", UUID.class),
                rs.getString("channel"),
                rs.getString("category"),
                rs.getString("title"),
                rs.getString("body"),
                parseMetadata(rs.getString("metadata_json")),
                rs.getBoolean("is_read"),
                toInstant(rs.getTimestamp("read_at")),
                toInstant(rs.getTimestamp("created_at"))
        );
    }

    private Map<String, Object> parseMetadata(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(rawJson, MAP_TYPE);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }
}
