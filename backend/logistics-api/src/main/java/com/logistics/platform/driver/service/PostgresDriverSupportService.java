package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.CreateSupportTicketRequest;
import com.logistics.platform.driver.dto.DriverSupportTicketDto;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * PostgreSQL-backed driver support ticket listing and creation service.
 */
public class PostgresDriverSupportService implements DriverSupportService {

    public static final Set<String> ALLOWED_CATEGORIES = Set.of(
            "CUSTOMER_UNREACHABLE",
            "DAMAGED_OR_LOST_PARCEL",
            "PAYOUT_OR_CASH",
            "KYC_OR_DOCUMENT",
            "APP_OR_GPS"
    );

    private static final DateTimeFormatter TICKET_DATE_FMT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final JdbcTemplate jdbc;

    public PostgresDriverSupportService(DataSource dataSource) {
        this(new JdbcTemplate(dataSource));
    }

    public PostgresDriverSupportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DriverSupportTicketDto> listTickets(UUID authenticatedUserId) {
        return jdbc.query(
                "SELECT t.id, t.ticket_number, t.category, t.booking_id, b.booking_number, " +
                        "t.subject, t.description, t.priority::TEXT AS priority, t.status::TEXT AS status, " +
                        "t.resolution_notes, t.resolved_at, t.created_at " +
                        "FROM public.support_tickets t " +
                        "LEFT JOIN public.bookings b ON b.id = t.booking_id " +
                        "WHERE t.requester_id = ? " +
                        "ORDER BY t.created_at DESC",
                this::mapTicket,
                authenticatedUserId
        );
    }

    @Override
    @Transactional
    public DriverSupportTicketDto createTicket(UUID authenticatedUserId, CreateSupportTicketRequest request) {
        String category = trimToNull(request.category());
        if (category == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TICKET_CATEGORY", "Support issue category is required.");
        }
        String normalizedCategory = category.toUpperCase(Locale.ROOT);
        if (!ALLOWED_CATEGORIES.contains(normalizedCategory)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TICKET_CATEGORY",
                    "Unsupported support category: " + category
            );
        }

        String subject = trimToNull(request.subject());
        String description = trimToNull(request.description());
        if (subject == null || subject.length() < 4) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TICKET_SUBJECT", "Subject must be at least 4 characters.");
        }
        if (description == null || description.length() < 10) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TICKET_DESCRIPTION", "Description must be at least 10 characters.");
        }

        String bookingNumber = trimToNull(request.bookingNumber());
        UUID bookingId = null;
        if (bookingNumber != null) {
            UUID driverId = resolveDriverProfileId(authenticatedUserId);
            List<BookingOwnerRow> bookings = jdbc.query(
                    "SELECT id, driver_id FROM public.bookings WHERE booking_number = ?",
                    (rs, i) -> new BookingOwnerRow(rs.getObject("id", UUID.class), rs.getObject("driver_id", UUID.class)),
                    bookingNumber
            );
            if (bookings.isEmpty()) {
                throw new ResourceNotFoundException("Booking not found: " + bookingNumber);
            }
            BookingOwnerRow booking = bookings.getFirst();
            if (booking.driverId() == null || !driverId.equals(booking.driverId())) {
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "TRIP_OWNERSHIP_FORBIDDEN",
                        "Booking " + bookingNumber + " does not belong to the authenticated driver."
                );
            }
            bookingId = booking.id();
        }

        String ticketNumber = generateTicketNumber();
        CreatedTicketRow created = jdbc.queryForObject(
                "INSERT INTO public.support_tickets (" +
                        "ticket_number, requester_id, booking_id, category, subject, description, priority, status" +
                        ") VALUES (?, ?, ?, ?, ?, ?, 'MEDIUM'::public.ticket_priority, 'OPEN'::public.ticket_status) " +
                        "RETURNING id, created_at",
                (rs, i) -> new CreatedTicketRow(
                        rs.getObject("id", UUID.class),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                ticketNumber,
                authenticatedUserId,
                bookingId,
                normalizedCategory,
                subject,
                description
        );
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "support:created:" + created.id(),
                        "SUPPORT_TICKET_CREATED",
                        com.logistics.platform.events.AdminEventCategory.SUPPORT,
                        authenticatedUserId,
                        "DRIVER",
                        bookingId,
                        "SUPPORT_TICKET",
                        created.id(),
                        "New DRIVER Support Ticket — " + ticketNumber,
                        subject + (bookingNumber != null ? " (Booking: " + bookingNumber + ")" : ""),
                        "/super-admin/support",
                        java.util.Map.of("ticketNumber", ticketNumber, "category", normalizedCategory, "requesterRole", "DRIVER")
                )
        );

        return new DriverSupportTicketDto(
                created.id(),
                ticketNumber,
                normalizedCategory,
                bookingId,
                bookingNumber,
                subject,
                description,
                "MEDIUM",
                "OPEN",
                null,
                null,
                created.createdAt()
        );
    }

    private UUID resolveDriverProfileId(UUID userId) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.driver_profiles WHERE user_id = ?",
                (rs, i) -> rs.getObject("id", UUID.class),
                userId
        );
        if (ids.isEmpty()) {
            throw new ResourceNotFoundException("Driver profile not found for authenticated user.");
        }
        return ids.getFirst();
    }

    private DriverSupportTicketDto mapTicket(ResultSet rs, int rowNum) throws SQLException {
        return new DriverSupportTicketDto(
                rs.getObject("id", UUID.class),
                rs.getString("ticket_number"),
                rs.getString("category"),
                rs.getObject("booking_id", UUID.class),
                rs.getString("booking_number"),
                rs.getString("subject"),
                rs.getString("description"),
                rs.getString("priority"),
                rs.getString("status"),
                rs.getString("resolution_notes"),
                toInstant(rs.getTimestamp("resolved_at")),
                toInstant(rs.getTimestamp("created_at"))
        );
    }

    private static String generateTicketNumber() {
        String datePart = TICKET_DATE_FMT.format(Instant.now());
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
        return "PM-TKT-" + datePart + "-" + suffix;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private record BookingOwnerRow(UUID id, UUID driverId) {
    }

    private record CreatedTicketRow(UUID id, Instant createdAt) {
    }
}
