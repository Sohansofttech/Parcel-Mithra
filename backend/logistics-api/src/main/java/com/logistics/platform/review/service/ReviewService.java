package com.logistics.platform.review.service;

import com.logistics.platform.common.constants.BookingStatus;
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
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Customer delivery review service backed by {@code public.reviews} and {@code public.driver_profiles.rating_avg}.
 */
@Service
public class ReviewService {

    private final JdbcTemplate jdbc;

    @Autowired
    public ReviewService(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource ds = dataSourceProvider.getIfAvailable();
        this.jdbc = ds != null ? new JdbcTemplate(ds) : null;
    }

    public ReviewService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record CreateReviewRequest(
            UUID bookingId,
            int rating,
            String comment
    ) {
    }

    public record ReviewResponse(
            UUID id,
            UUID bookingId,
            UUID driverId,
            int rating,
            String comment,
            Instant createdAt
    ) {
    }

    @Transactional
    public ReviewResponse submitReview(UUID userId, CreateReviewRequest request) {
        requireDatabase();
        if (request == null || request.bookingId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BOOKING_ID_REQUIRED", "Booking ID is required.");
        }
        if (request.rating() < 1 || request.rating() > 5) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RATING", "Rating must be between 1 and 5.");
        }
        String cleanComment = request.comment() != null ? request.comment().trim() : null;
        if (cleanComment != null && cleanComment.isEmpty()) {
            cleanComment = null;
        }
        if (cleanComment != null && cleanComment.length() > 500) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_COMMENT", "Review comment cannot exceed 500 characters.");
        }

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT b.id, b.customer_id, b.driver_id, b.status::TEXT AS status, cp.user_id AS owner_user_id " +
                "FROM public.bookings b JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                "WHERE b.id = ? FOR UPDATE",
                request.bookingId()
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + request.bookingId());
        }
        Map<String, Object> booking = rows.getFirst();
        if (!userId.equals(booking.get("owner_user_id"))) {
            throw new ForbiddenException("Only the booking customer can rate this delivery.");
        }
        String status = String.valueOf(booking.get("status"));
        if (!BookingStatus.COMPLETED.name().equals(status)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "BOOKING_NOT_COMPLETED",
                    "You can rate a delivery only after it has been marked COMPLETED."
            );
        }
        UUID driverId = (UUID) booking.get("driver_id");
        if (driverId == null) {
            throw new ApiException(HttpStatus.CONFLICT, "DRIVER_NOT_ASSIGNED", "No driver is assigned to this booking.");
        }

        Long existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.reviews WHERE booking_id = ?",
                Long.class,
                request.bookingId()
        );
        if (existing != null && existing > 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "REVIEW_ALREADY_SUBMITTED",
                    "A rating has already been submitted for this booking."
            );
        }

        UUID customerId = (UUID) booking.get("customer_id");
        UUID reviewId = UUID.randomUUID();
        Timestamp createdTs = jdbc.queryForObject(
                "INSERT INTO public.reviews (id, booking_id, customer_id, driver_id, rating, comment) " +
                "VALUES (?, ?, ?, ?, ?, ?) RETURNING created_at",
                Timestamp.class,
                reviewId,
                request.bookingId(),
                customerId,
                driverId,
                request.rating(),
                cleanComment
        );

        jdbc.update(
                "UPDATE public.driver_profiles SET rating_avg = COALESCE((" +
                "    SELECT ROUND(AVG(r.rating)::numeric, 2) FROM public.reviews r WHERE r.driver_id = ?" +
                "), 0.00) WHERE id = ?",
                driverId,
                driverId
        );

        return new ReviewResponse(
                reviewId,
                request.bookingId(),
                driverId,
                request.rating(),
                cleanComment,
                createdTs != null ? createdTs.toInstant() : Instant.now()
        );
    }

    @Transactional(readOnly = true)
    public ReviewResponse getByBookingId(UUID userId, UUID bookingId) {
        requireDatabase();
        List<ReviewResponse> rows = jdbc.query(
                "SELECT r.id, r.booking_id, r.driver_id, r.rating, r.comment, r.created_at " +
                "FROM public.reviews r " +
                "JOIN public.customer_profiles cp ON cp.id = r.customer_id " +
                "WHERE r.booking_id = ? AND cp.user_id = ?",
                (rs, i) -> new ReviewResponse(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getInt("rating"),
                        rs.getString("comment"),
                        rs.getTimestamp("created_at") != null ? rs.getTimestamp("created_at").toInstant() : null
                ),
                bookingId,
                userId
        );
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private void requireDatabase() {
        if (jdbc == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DATABASE_NOT_CONFIGURED",
                    "Supabase PostgreSQL is not configured on this server.");
        }
    }
}
