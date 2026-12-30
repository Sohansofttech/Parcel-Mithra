package com.logistics.platform.dispatch.service;

import com.logistics.platform.notification.service.CustomerNotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Automatic two-wheeler agent matching and offer retry service.
 * Reuses {@code driver_assignments}, {@code driver_profiles}, {@code vehicles},
 * {@code trip_locations}, {@code dispatch_events}, and {@code notifications}.
 *
 * <p>Guarantees:
 * <ul>
 *   <li>Only {@code is_active = TRUE}, {@code kyc_status = 'APPROVED'}, {@code availability_status = 'ONLINE'}
 *       agents with an active approved vehicle and zero active trips are eligible.</li>
 *   <li>Never hardcodes agent IDs or assigns unverified/unavailable drivers.</li>
 *   <li>Uses {@code FOR UPDATE} row locking to prevent duplicate offers and race conditions.</li>
 *   <li>Ranks eligible agents by Haversine distance from latest real GPS ping (fallback: rating & completed trips).</li>
 * </ul>
 */
@Service
public class DispatchService {

    private static final Logger log = LoggerFactory.getLogger(DispatchService.class);
    private static final long OFFER_EXPIRY_SECONDS = 120L;
    private static final String ACTIVE_STATUSES_SQL =
            "('DRIVER_ASSIGNED','DRIVER_ARRIVED_PICKUP','LOADING','IN_TRANSIT','ARRIVED_DROP')";
    private static final Set<String> DISPATCHABLE_STATUSES = Set.of("REQUESTED", "SEARCHING_DRIVER");

    private final JdbcTemplate jdbc;

    @Autowired
    public DispatchService(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource ds = dataSourceProvider.getIfAvailable();
        this.jdbc = ds != null ? new JdbcTemplate(ds) : null;
    }

    public DispatchService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record DispatchResult(
            UUID bookingId,
            boolean offered,
            UUID assignmentId,
            UUID selectedDriverId,
            Double distanceKm,
            String reason
    ) {
    }

    private record CandidateDriver(
            UUID driverId,
            UUID userId,
            UUID vehicleId,
            Double latitude,
            Double longitude,
            BigDecimal ratingAvg,
            int completedTrips,
            Double distanceKm
    ) {
    }

    @Transactional
    public DispatchResult dispatchBooking(UUID bookingId) {
        if (jdbc == null) {
            return new DispatchResult(bookingId, false, null, null, null, "DATABASE_UNAVAILABLE");
        }

        List<Map<String, Object>> bookingRows = jdbc.queryForList(
                "SELECT b.id, b.booking_number, b.status::TEXT AS status, b.driver_id, b.vehicle_category_id, " +
                        "cp.user_id AS customer_user_id, " +
                        "(SELECT ps.latitude FROM public.booking_stops ps WHERE ps.booking_id = b.id AND ps.stop_type = 'PICKUP' ORDER BY ps.sequence_order ASC LIMIT 1) AS pickup_lat, " +
                        "(SELECT ps.longitude FROM public.booking_stops ps WHERE ps.booking_id = b.id AND ps.stop_type = 'PICKUP' ORDER BY ps.sequence_order ASC LIMIT 1) AS pickup_lng, " +
                        "(SELECT pay.payment_method::TEXT FROM public.payments pay WHERE pay.booking_id = b.id ORDER BY pay.created_at DESC LIMIT 1) AS payment_method " +
                        "FROM public.bookings b " +
                        "JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                        "WHERE b.id = ? FOR UPDATE OF b",
                bookingId
        );
        if (bookingRows.isEmpty()) {
            return new DispatchResult(bookingId, false, null, null, null, "BOOKING_NOT_FOUND");
        }

        Map<String, Object> booking = bookingRows.getFirst();
        String currentStatus = String.valueOf(booking.get("status"));
        if (booking.get("driver_id") != null || !DISPATCHABLE_STATUSES.contains(currentStatus)) {
            return new DispatchResult(bookingId, false, null, null, null, "NOT_DISPATCHABLE");
        }

        // Prevent duplicate concurrent active offers for the same booking
        Long openOfferCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.driver_assignments " +
                        "WHERE booking_id = ? AND assignment_status = 'OFFERED' AND (expires_at IS NULL OR expires_at > NOW())",
                Long.class, bookingId
        );
        if (openOfferCount != null && openOfferCount > 0L) {
            return new DispatchResult(bookingId, false, null, null, null, "OFFER_ALREADY_ACTIVE");
        }

        UUID bookingCategoryId = (UUID) booking.get("vehicle_category_id");
        UUID customerUserId = (UUID) booking.get("customer_user_id");
        String bookingNumber = String.valueOf(booking.get("booking_number"));
        Double pickupLat = (Double) booking.get("pickup_lat");
        Double pickupLng = (Double) booking.get("pickup_lng");
        boolean isCod = "CASH_ON_DELIVERY".equals(String.valueOf(booking.get("payment_method")));

        // Transition REQUESTED -> SEARCHING_DRIVER when entering dispatch
        if ("REQUESTED".equals(currentStatus)) {
            jdbc.update(
                    "UPDATE public.bookings SET status = 'SEARCHING_DRIVER'::public.booking_status WHERE id = ?",
                    bookingId
            );
            jdbc.update(
                    "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                            "VALUES (?, 'REQUESTED'::public.booking_status, 'SEARCHING_DRIVER'::public.booking_status, NULL, 'Automatic dispatch started')",
                    bookingId
            );
        }

        List<CandidateDriver> candidates = findEligibleCandidates(bookingId, bookingCategoryId, pickupLat, pickupLng, isCod);
        if (candidates.isEmpty()) {
            jdbc.update(
                    "INSERT INTO public.dispatch_events (booking_id, event_type, payload) " +
                            "VALUES (?, 'NO_ELIGIBLE_AGENT', '{}'::jsonb)",
                    bookingId
            );
            CustomerNotificationService.insertInApp(
                    jdbc, customerUserId, bookingId, "BOOKING",
                    "Searching for a Partner — " + bookingNumber,
                    "No verified delivery partner is immediately available nearby. Your booking remains in SEARCHING_DRIVER and we will retry automatically."
            );
            return new DispatchResult(bookingId, false, null, null, null, "NO_ELIGIBLE_AGENT");
        }

        CandidateDriver best = candidates.getFirst();
        UUID assignmentId = UUID.randomUUID();
        Instant expiresAt = Instant.now().plusSeconds(OFFER_EXPIRY_SECONDS);

        jdbc.update(
                "INSERT INTO public.driver_assignments (id, booking_id, driver_id, vehicle_id, assignment_status, offered_at, expires_at, notes) " +
                        "VALUES (?, ?, ?, ?, 'OFFERED', NOW(), ?, 'Auto-matched delivery offer')",
                assignmentId, bookingId, best.driverId(), best.vehicleId(), Timestamp.from(expiresAt)
        );
        jdbc.update(
                "INSERT INTO public.dispatch_events (booking_id, assignment_id, event_type, payload) " +
                        "VALUES (?, ?, 'AUTO_OFFER_CREATED', jsonb_build_object('driverId', ?::text, 'vehicleId', ?::text))",
                bookingId, assignmentId, best.driverId().toString(),
                best.vehicleId() != null ? best.vehicleId().toString() : null
        );

        String distLabel = best.distanceKm() != null
                ? String.format(" (~%.1f km from pickup)", best.distanceKm())
                : "";
        CustomerNotificationService.insertInApp(
                jdbc, best.userId(), bookingId, "BOOKING",
                "New Delivery Offer — " + bookingNumber,
                "A verified two-wheeler delivery request is ready" + distLabel + ". Accept within 2 minutes."
        );

        log.info("Auto-dispatched booking {} to driver {} (assignment={})", bookingId, best.driverId(), assignmentId);
        return new DispatchResult(bookingId, true, assignmentId, best.driverId(), best.distanceKm(), "OFFERED");
    }

    @Transactional
    public int expireAndRetryStaleOffers() {
        if (jdbc == null) {
            return 0;
        }
        List<UUID> expiredBookingIds = jdbc.query(
                "WITH expired AS (" +
                        "  UPDATE public.driver_assignments " +
                        "  SET assignment_status = 'EXPIRED', responded_at = NOW() " +
                        "  WHERE assignment_status = 'OFFERED' AND expires_at IS NOT NULL AND expires_at <= NOW() " +
                        "  RETURNING id, booking_id" +
                        ") " +
                        "SELECT DISTINCT booking_id FROM expired",
                (rs, i) -> rs.getObject(1, UUID.class)
        );

        for (UUID bookingId : expiredBookingIds) {
            jdbc.update(
                    "INSERT INTO public.dispatch_events (booking_id, event_type, payload) " +
                            "VALUES (?, 'OFFER_EXPIRED_RETRY', '{}'::jsonb)",
                    bookingId
            );
            dispatchBooking(bookingId);
        }
        return expiredBookingIds.size();
    }

    private List<CandidateDriver> findEligibleCandidates(
            UUID bookingId,
            UUID bookingCategoryId,
            Double pickupLat,
            Double pickupLng,
            boolean isCod
    ) {
        String sql =
                "SELECT dp.id AS driver_id, dp.user_id, v.id AS vehicle_id, " +
                        "dp.rating_avg, dp.completed_trips_count, " +
                        "tl.latitude AS last_lat, tl.longitude AS last_lng " +
                        "FROM public.driver_profiles dp " +
                        "JOIN LATERAL (" +
                        "  SELECT v1.id FROM public.vehicles v1 " +
                        "  WHERE v1.driver_id = dp.id AND v1.is_active = TRUE AND v1.is_available = TRUE " +
                        "    AND v1.compliance_status = 'APPROVED'::public.kyc_status " +
                        "    AND (?::uuid IS NULL OR v1.category_id = ?::uuid) " +
                        "  ORDER BY v1.created_at DESC LIMIT 1" +
                        ") v ON TRUE " +
                        "LEFT JOIN LATERAL (" +
                        "  SELECT latitude, longitude FROM public.trip_locations t " +
                        "  WHERE t.driver_id = dp.id ORDER BY t.recorded_at DESC LIMIT 1" +
                        ") tl ON TRUE " +
                        "WHERE dp.is_active = TRUE " +
                        "  AND dp.kyc_status = 'APPROVED' " +
                        "  AND dp.availability_status = 'ONLINE' " +
                        "  AND (? = FALSE OR COALESCE(dp.cash_jobs_blocked, FALSE) = FALSE) " +
                        "  AND NOT EXISTS (" +
                        "    SELECT 1 FROM public.bookings ab WHERE ab.driver_id = dp.id AND ab.status IN " + ACTIVE_STATUSES_SQL +
                        "  ) " +
                        "  AND NOT EXISTS (" +
                        "    SELECT 1 FROM public.driver_assignments da " +
                        "    WHERE da.booking_id = ? AND da.driver_id = dp.id AND da.assignment_status IN ('OFFERED','REJECTED','EXPIRED')" +
                        "  )";

        List<CandidateDriver> raw = jdbc.query(
                sql,
                (rs, i) -> {
                    Double dLat = (Double) rs.getObject("last_lat");
                    Double dLng = (Double) rs.getObject("last_lng");
                    Double dist = (pickupLat != null && pickupLng != null && dLat != null && dLng != null)
                            ? haversineKm(pickupLat, pickupLng, dLat, dLng)
                            : null;
                    return new CandidateDriver(
                            rs.getObject("driver_id", UUID.class),
                            rs.getObject("user_id", UUID.class),
                            rs.getObject("vehicle_id", UUID.class),
                            dLat,
                            dLng,
                            rs.getBigDecimal("rating_avg") != null ? rs.getBigDecimal("rating_avg") : BigDecimal.ZERO,
                            rs.getInt("completed_trips_count"),
                            dist
                    );
                },
                bookingCategoryId,
                bookingCategoryId,
                isCod,
                bookingId
        );

        return raw.stream()
                .sorted(Comparator
                        .comparing(CandidateDriver::distanceKm, Comparator.nullsLast(Double::compareTo))
                        .thenComparing(CandidateDriver::ratingAvg, Comparator.reverseOrder())
                        .thenComparing(CandidateDriver::completedTrips, Comparator.reverseOrder()))
                .toList();
    }

    /**
     * Computes great-circle distance in kilometres between two WGS-84 coordinates.
     */
    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        final double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return Math.round(earthRadiusKm * c * 100.0) / 100.0;
    }

    /**
     * Optional scheduled retry worker disabled unless {@code app.dispatch.scheduler-enabled=true}.
     */
    @Component
    @EnableScheduling
    @ConditionalOnProperty(name = "app.dispatch.scheduler-enabled", havingValue = "true")
    public static class DispatchRetryScheduler {

        private final DispatchService dispatchService;

        public DispatchRetryScheduler(DispatchService dispatchService) {
            this.dispatchService = dispatchService;
        }

        @Scheduled(fixedDelayString = "${app.dispatch.retry-interval-ms:30000}")
        public void scheduledRetry() {
            try {
                int retried = dispatchService.expireAndRetryStaleOffers();
                if (retried > 0) {
                    log.info("Retried dispatch for {} booking(s) after offer expiry.", retried);
                }
            } catch (Exception ex) {
                log.warn("Scheduled dispatch retry failed: {}", ex.getMessage());
            }
        }
    }
}
