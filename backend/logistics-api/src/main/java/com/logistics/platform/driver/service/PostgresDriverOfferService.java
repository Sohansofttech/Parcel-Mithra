package com.logistics.platform.driver.service;

import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.dispatch.dto.DispatchResultResponse;
import com.logistics.platform.dispatch.service.DispatchService;
import com.logistics.platform.driver.dto.DeclineOfferRequest;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverOfferDto;
import com.logistics.platform.driver.dto.DriverOfferStopDto;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Member 2 Driver Portal offer compatibility adapter.
 * Delegates all offer acceptance and decline mutations to the canonical {@link DispatchService}
 * while preserving {@link DriverOfferDto} and {@link DriverActiveTripDto} read projections.
 */
public class PostgresDriverOfferService implements DriverOfferService {

    public static final List<String> DRIVER_ASSIGNED_ALLOWED_TRANSITIONS = List.of(
            "HEADING_TO_PICKUP",
            BookingStatus.DRIVER_ARRIVED_PICKUP.name(),
            BookingStatus.CANCELLED_BY_DRIVER.name()
    );

    private static final String TWO_WHEELER_CATEGORY = "TWO_WHEELER";
    private static final BigDecimal DEFAULT_COMMISSION_PCT = new BigDecimal("15.00");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final Set<String> VALID_FILTER_STATUSES = Set.of("AVAILABLE", "ACCEPTED", "DECLINED", "EXPIRED");
    private static final Set<String> ACCEPTABLE_BOOKING_STATUSES = Set.of(
            BookingStatus.REQUESTED.name(),
            BookingStatus.SEARCHING_DRIVER.name()
    );

    private final JdbcTemplate jdbc;
    private final DispatchService dispatchService;

    public PostgresDriverOfferService(DataSource dataSource, DispatchService dispatchService) {
        this(new JdbcTemplate(dataSource), dispatchService);
    }

    public PostgresDriverOfferService(JdbcTemplate jdbc, DispatchService dispatchService) {
        this.jdbc = jdbc;
        this.dispatchService = dispatchService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DriverOfferDto> listOffers(UUID authenticatedUserId, String statusFilter) {
        String normalizedFilter = normalizeFilter(statusFilter);
        UUID driverId = resolveDriverProfileId(authenticatedUserId);

        List<OfferRow> rows = jdbc.query(
                offerSelectSql("WHERE da.driver_id = ?") + " ORDER BY da.offered_at DESC",
                this::mapOfferRow,
                driverId
        );

        return rows.stream()
                .map(this::toOfferDto)
                .filter(dto -> normalizedFilter == null || normalizedFilter.equals(dto.offerStatus()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DriverOfferDto getOffer(UUID authenticatedUserId, UUID jobId) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        List<OfferRow> rows = jdbc.query(
                offerSelectSql("WHERE da.id = ? AND da.driver_id = ?"),
                this::mapOfferRow,
                jobId,
                driverId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Job offer not found: " + jobId);
        }
        return toOfferDto(rows.getFirst());
    }

    @Override
    @Transactional
    public DriverActiveTripDto acceptOffer(UUID authenticatedUserId, UUID jobId) {
        DispatchResultResponse result = dispatchService.acceptOffer(jobId, authenticatedUserId);
        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        return loadActiveTripByBookingId(result.bookingId(), driverId);
    }

    @Override
    @Transactional
    public DriverOfferDto declineOffer(UUID authenticatedUserId, UUID jobId, DeclineOfferRequest request) {
        String reason = request != null ? request.reason() : null;
        dispatchService.declineOffer(jobId, reason, authenticatedUserId);
        return getOffer(authenticatedUserId, jobId);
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

    private UUID resolveActiveVehicleId(UUID driverId) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.vehicles WHERE driver_id = ? AND is_active = TRUE ORDER BY created_at DESC LIMIT 1",
                (rs, i) -> rs.getObject("id", UUID.class),
                driverId
        );
        return ids.isEmpty() ? null : ids.getFirst();
    }

    private DriverActiveTripDto loadActiveTripByBookingId(UUID bookingId, UUID driverId) {
        List<OfferRow> rows = jdbc.query(
                "SELECT NULL::UUID AS assignment_id, " +
                        "'ACCEPTED'::TEXT AS assignment_status, " +
                        "FALSE AS offer_expired, " +
                        "NULL::TIMESTAMPTZ AS expires_at, " +
                        "b.started_at AS offered_at, " +
                        "NULL::TEXT AS notes, " +
                        "b.id AS booking_id, " +
                        "b.booking_number, " +
                        "b.status::TEXT AS booking_status, " +
                        "vc.code AS two_wheeler_type, " +
                        "COALESCE(sz.city, 'Bengaluru') AS city, " +
                        "b.goods_description, " +
                        "b.estimated_weight_kg, " +
                        "b.estimated_distance_km, " +
                        "b.estimated_duration_min, " +
                        "COALESCE(b.final_amount_inr, b.quoted_amount_inr, 0.00) AS estimated_fare_inr, " +
                        "COALESCE(pr.platform_commission_pct, 15.00) AS platform_commission_pct, " +
                        "pay.payment_method, " +
                        "pay.amount_inr AS payment_amount_inr, " +
                        "b.currency, " +
                        "b.started_at, " +
                        "b.pickup_otp_verified_at " +
                        "FROM public.bookings b " +
                        "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " +
                        "LEFT JOIN public.service_zones sz ON sz.id = b.service_zone_id " +
                        "LEFT JOIN public.fare_breakdowns fb ON fb.booking_id = b.id " +
                        "LEFT JOIN public.pricing_rules pr ON pr.id = fb.pricing_rule_id " +
                        "LEFT JOIN LATERAL (" +
                        "    SELECT p.payment_method::TEXT AS payment_method, p.amount_inr " +
                        "    FROM public.payments p " +
                        "    WHERE p.booking_id = b.id " +
                        "    ORDER BY p.created_at DESC LIMIT 1" +
                        ") pay ON TRUE " +
                        "WHERE b.id = ? AND b.driver_id = ?",
                this::mapOfferRow,
                bookingId,
                driverId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Active trip not found: " + bookingId);
        }
        OfferRow row = rows.getFirst();
        List<DriverOfferStopDto> stops = loadStopsForBooking(bookingId);
        BigDecimal driverPayout = computeDriverPayout(row.estimatedFareInr(), row.platformCommissionPct());
        BigDecimal collectCash = resolveCollectCashInr(row.paymentMethod(), row.paymentAmountInr(), row.estimatedFareInr());

        return new DriverActiveTripDto(
                row.bookingId(),
                row.bookingNumber(),
                row.bookingStatus(),
                DRIVER_ASSIGNED_ALLOWED_TRANSITIONS,
                TWO_WHEELER_CATEGORY,
                row.twoWheelerType(),
                row.city(),
                row.goodsDescription(),
                row.estimatedWeightKg(),
                row.estimatedDistanceKm(),
                row.estimatedDurationMin(),
                row.estimatedFareInr(),
                driverPayout,
                row.paymentMethod() != null ? row.paymentMethod() : "RAZORPAY_UPI",
                collectCash,
                row.currency(),
                row.startedAt(),
                row.pickupOtpVerifiedAt(),
                row.startedAt() != null ? Map.of("acceptedAt", row.startedAt()) : Map.of(),
                stops
        );
    }

    private String offerSelectSql(String whereClause) {
        return "SELECT da.id AS assignment_id, " +
                "da.assignment_status, " +
                "(da.expires_at IS NOT NULL AND da.expires_at <= NOW()) AS offer_expired, " +
                "da.expires_at, " +
                "da.offered_at, " +
                "da.notes, " +
                "b.id AS booking_id, " +
                "b.booking_number, " +
                "b.status::TEXT AS booking_status, " +
                "vc.code AS two_wheeler_type, " +
                "COALESCE(sz.city, 'Bengaluru') AS city, " +
                "b.goods_description, " +
                "b.estimated_weight_kg, " +
                "b.estimated_distance_km, " +
                "b.estimated_duration_min, " +
                "COALESCE(b.final_amount_inr, b.quoted_amount_inr, 0.00) AS estimated_fare_inr, " +
                "COALESCE(pr.platform_commission_pct, 15.00) AS platform_commission_pct, " +
                "pay.payment_method, " +
                "pay.amount_inr AS payment_amount_inr, " +
                "b.currency, " +
                "b.started_at, " +
                "b.pickup_otp_verified_at " +
                "FROM public.driver_assignments da " +
                "JOIN public.bookings b ON b.id = da.booking_id " +
                "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " +
                "LEFT JOIN public.service_zones sz ON sz.id = b.service_zone_id " +
                "LEFT JOIN public.fare_breakdowns fb ON fb.booking_id = b.id " +
                "LEFT JOIN public.pricing_rules pr ON pr.id = fb.pricing_rule_id " +
                "LEFT JOIN LATERAL (" +
                "    SELECT p.payment_method::TEXT AS payment_method, p.amount_inr " +
                "    FROM public.payments p " +
                "    WHERE p.booking_id = b.id " +
                "    ORDER BY p.created_at DESC LIMIT 1" +
                ") pay ON TRUE " +
                whereClause;
    }

    private OfferRow mapOfferRow(ResultSet rs, int rowNum) throws SQLException {
        return new OfferRow(
                rs.getObject("assignment_id", UUID.class),
                rs.getString("assignment_status"),
                rs.getBoolean("offer_expired"),
                toInstant(rs.getTimestamp("expires_at")),
                toInstant(rs.getTimestamp("offered_at")),
                rs.getString("notes"),
                rs.getObject("booking_id", UUID.class),
                rs.getString("booking_number"),
                rs.getString("booking_status"),
                rs.getString("two_wheeler_type"),
                rs.getString("city"),
                rs.getString("goods_description"),
                rs.getBigDecimal("estimated_weight_kg"),
                rs.getBigDecimal("estimated_distance_km"),
                (Integer) rs.getObject("estimated_duration_min"),
                rs.getBigDecimal("estimated_fare_inr"),
                rs.getBigDecimal("platform_commission_pct"),
                rs.getString("payment_method"),
                rs.getBigDecimal("payment_amount_inr"),
                rs.getString("currency"),
                toInstant(rs.getTimestamp("started_at")),
                toInstant(rs.getTimestamp("pickup_otp_verified_at"))
        );
    }

    private DriverOfferDto toOfferDto(OfferRow row) {
        String mappedOfferStatus = mapOfferStatus(row.assignmentStatus(), row.offerExpired());
        String effectiveStatus = "EXPIRED".equals(mappedOfferStatus) && ACCEPTABLE_BOOKING_STATUSES.contains(row.bookingStatus())
                ? BookingStatus.EXPIRED.name()
                : row.bookingStatus();

        List<DriverOfferStopDto> stops = loadStopsForBooking(row.bookingId());
        DriverOfferStopDto pickupStop = stops.stream()
                .filter(s -> "PICKUP".equals(s.stopType()))
                .findFirst()
                .orElse(stops.isEmpty() ? null : stops.getFirst());
        DriverOfferStopDto dropStop = stops.stream()
                .filter(s -> "DROP".equals(s.stopType()))
                .reduce((first, second) -> second)
                .orElse(stops.size() > 1 ? stops.getLast() : null);

        BigDecimal driverPayout = computeDriverPayout(row.estimatedFareInr(), row.platformCommissionPct());
        String effectivePaymentMethod = row.paymentMethod() != null ? row.paymentMethod() : "RAZORPAY_UPI";
        BigDecimal collectCash = resolveCollectCashInr(effectivePaymentMethod, row.paymentAmountInr(), row.estimatedFareInr());

        return new DriverOfferDto(
                row.assignmentId(),
                row.bookingId(),
                row.bookingNumber(),
                effectiveStatus,
                mappedOfferStatus,
                TWO_WHEELER_CATEGORY,
                row.twoWheelerType(),
                row.city(),
                summarizeStopArea(pickupStop, "Pickup"),
                summarizeStopArea(dropStop, "Drop"),
                pickupStop,
                dropStop,
                stops,
                row.goodsDescription(),
                row.estimatedWeightKg(),
                row.estimatedDistanceKm(),
                row.estimatedDurationMin(),
                row.estimatedFareInr(),
                driverPayout,
                effectivePaymentMethod,
                collectCash,
                row.currency(),
                row.expiresAt(),
                row.offeredAt(),
                "DECLINED".equals(mappedOfferStatus) ? row.notes() : null
        );
    }

    private List<DriverOfferStopDto> loadStopsForBooking(UUID bookingId) {
        return jdbc.query(
                "SELECT id, stop_type::TEXT AS stop_type, sequence_order, address_line, landmark, " +
                        "contact_name, contact_phone, latitude, longitude, arrived_at, completed_at " +
                        "FROM public.booking_stops WHERE booking_id = ? ORDER BY sequence_order ASC",
                (rs, i) -> new DriverOfferStopDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("stop_type"),
                        rs.getInt("sequence_order"),
                        rs.getString("address_line"),
                        rs.getString("landmark"),
                        rs.getString("contact_name"),
                        rs.getString("contact_phone"),
                        (Double) rs.getObject("latitude"),
                        (Double) rs.getObject("longitude"),
                        toInstant(rs.getTimestamp("arrived_at")),
                        toInstant(rs.getTimestamp("completed_at"))
                ),
                bookingId
        );
    }

    private static String mapOfferStatus(String assignmentStatus, boolean expired) {
        if (assignmentStatus == null) {
            return "EXPIRED";
        }
        return switch (assignmentStatus) {
            case "OFFERED" -> expired ? "EXPIRED" : "AVAILABLE";
            case "ACCEPTED", "COMPLETED" -> "ACCEPTED";
            case "REJECTED" -> "DECLINED";
            case "EXPIRED", "UNASSIGNED" -> "EXPIRED";
            default -> "EXPIRED";
        };
    }

    private static String normalizeFilter(String statusFilter) {
        if (statusFilter == null || statusFilter.isBlank()) {
            return null;
        }
        String normalized = statusFilter.trim().toUpperCase(Locale.ROOT);
        if (!VALID_FILTER_STATUSES.contains(normalized)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_OFFER_STATUS",
                    "Offer status filter must be one of: AVAILABLE, ACCEPTED, DECLINED, EXPIRED."
            );
        }
        return normalized;
    }

    private static BigDecimal computeDriverPayout(BigDecimal fareInr, BigDecimal commissionPct) {
        if (fareInr == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal pct = commissionPct != null ? commissionPct : DEFAULT_COMMISSION_PCT;
        BigDecimal payoutFraction = BigDecimal.ONE.subtract(pct.divide(ONE_HUNDRED, 6, RoundingMode.HALF_UP));
        return fareInr.multiply(payoutFraction).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal resolveCollectCashInr(String paymentMethod, BigDecimal paymentAmount, BigDecimal fareAmount) {
        if (!"CASH_ON_DELIVERY".equals(paymentMethod)) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal amount = paymentAmount != null ? paymentAmount : fareAmount;
        return amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private static String summarizeStopArea(DriverOfferStopDto stop, String fallback) {
        if (stop == null) {
            return fallback;
        }
        if (stop.landmark() != null && !stop.landmark().isBlank()) {
            return stop.landmark();
        }
        if (stop.addressLine() != null && !stop.addressLine().isBlank()) {
            return stop.addressLine();
        }
        return fallback;
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private record DriverLockRow(UUID driverId, String kycStatus, String availabilityStatus, boolean cashJobsBlocked) {
    }

    private record AssignmentLockRow(
            UUID id,
            UUID bookingId,
            UUID vehicleId,
            String assignmentStatus,
            boolean expired
    ) {
    }

    private record BookingLockRow(UUID id, UUID customerUserId, String bookingNumber, String status, UUID driverId) {
    }

    private record OfferRow(
            UUID assignmentId,
            String assignmentStatus,
            boolean offerExpired,
            Instant expiresAt,
            Instant offeredAt,
            String notes,
            UUID bookingId,
            String bookingNumber,
            String bookingStatus,
            String twoWheelerType,
            String city,
            String goodsDescription,
            BigDecimal estimatedWeightKg,
            BigDecimal estimatedDistanceKm,
            Integer estimatedDurationMin,
            BigDecimal estimatedFareInr,
            BigDecimal platformCommissionPct,
            String paymentMethod,
            BigDecimal paymentAmountInr,
            String currency,
            Instant startedAt,
            Instant pickupOtpVerifiedAt
    ) {
    }
}
