package com.logistics.platform.customer.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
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
 * Customer support ticket listing and creation service backed by {@code public.support_tickets}.
 */
@Service
public class CustomerSupportService {

    public static final Set<String> ALLOWED_CATEGORIES = Set.of(
            "BOOKING",
            "PAYMENT",
            "DELIVERY"
    );

    private static final DateTimeFormatter TICKET_DATE_FMT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final JdbcTemplate jdbc;

    @Autowired
    public CustomerSupportService(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource ds = dataSourceProvider.getIfAvailable();
        this.jdbc = ds != null ? new JdbcTemplate(ds) : null;
    }

    public CustomerSupportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record CreateCustomerTicketRequest(
            String category,
            String bookingNumber,
            String subject,
            String description
    ) {
    }

    public record CustomerSupportTicketDto(
            UUID id,
            String ticketNumber,
            String category,
            UUID bookingId,
            String bookingNumber,
            String subject,
            String description,
            String priority,
            String status,
            String resolutionNotes,
            Instant resolvedAt,
            Instant createdAt
    ) {
    }

    @Transactional(readOnly = true)
    public List<CustomerSupportTicketDto> listTickets(UUID authenticatedUserId) {
        requireDatabase();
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

    @Transactional
    public CustomerSupportTicketDto createTicket(UUID authenticatedUserId, CreateCustomerTicketRequest request) {
        requireDatabase();
        String category = trimToNull(request != null ? request.category() : null);
        if (category == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TICKET_CATEGORY", "Support topic is required.");
        }
        String normalizedCategory = category.toUpperCase(Locale.ROOT);
        if (!ALLOWED_CATEGORIES.contains(normalizedCategory)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TICKET_CATEGORY",
                    "Unsupported support category: " + category);
        }

        String description = trimToNull(request.description());
        if (description == null || description.length() < 10) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TICKET_DESCRIPTION",
                    "Issue details must be at least 10 characters.");
        }
        String subject = trimToNull(request.subject());
        if (subject == null) {
            subject = switch (normalizedCategory) {
                case "PAYMENT" -> "Payment & Receipt Support";
                case "DELIVERY" -> "Delivery / Driver Support";
                default -> "Booking Support Request";
            };
        } else if (subject.length() < 4) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TICKET_SUBJECT",
                    "Subject must be at least 4 characters.");
        }

        String bookingNumber = trimToNull(request.bookingNumber());
        UUID bookingId = null;
        if (bookingNumber != null) {
            UUID customerProfileId = resolveCustomerProfileId(authenticatedUserId);
            List<MapRow> bookings = jdbc.query(
                    "SELECT id, customer_id FROM public.bookings WHERE booking_number = ?",
                    (rs, i) -> new MapRow(rs.getObject("id", UUID.class), rs.getObject("customer_id", UUID.class)),
                    bookingNumber
            );
            if (bookings.isEmpty()) {
                throw new ResourceNotFoundException("Booking not found: " + bookingNumber);
            }
            MapRow booking = bookings.getFirst();
            if (!customerProfileId.equals(booking.customerId())) {
                throw new ForbiddenException("Booking " + bookingNumber + " does not belong to your account.");
            }
            bookingId = booking.id();
        }

        String ticketNumber = generateTicketNumber();
        CreatedRow created = jdbc.queryForObject(
                "INSERT INTO public.support_tickets (" +
                "ticket_number, requester_id, booking_id, category, subject, description, priority, status" +
                ") VALUES (?, ?, ?, ?, ?, ?, 'MEDIUM'::public.ticket_priority, 'OPEN'::public.ticket_status) " +
                "RETURNING id, created_at",
                (rs, i) -> new CreatedRow(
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

        return new CustomerSupportTicketDto(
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

    private UUID resolveCustomerProfileId(UUID userId) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.customer_profiles WHERE user_id = ?",
                (rs, i) -> rs.getObject("id", UUID.class),
                userId
        );
        if (ids.isEmpty()) {
            throw new ResourceNotFoundException("Customer profile not found for authenticated user.");
        }
        return ids.getFirst();
    }

    private CustomerSupportTicketDto mapTicket(ResultSet rs, int rowNum) throws SQLException {
        return new CustomerSupportTicketDto(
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

    private void requireDatabase() {
        if (jdbc == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DATABASE_NOT_CONFIGURED",
                    "Supabase PostgreSQL is not configured on this server.");
        }
    }

    private static String generateTicketNumber() {
        String datePart = TICKET_DATE_FMT.format(Instant.now());
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
        return "PM-TKT-" + datePart + "-" + suffix;
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private record MapRow(UUID id, UUID customerId) {
    }

    private record CreatedRow(UUID id, Instant createdAt) {
    }
}
