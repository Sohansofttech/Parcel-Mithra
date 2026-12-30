package com.logistics.platform.driver.service;

import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverOfferStopDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto.PodSummaryDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import com.logistics.platform.driver.dto.TripTransitionRequest;
import com.logistics.platform.driver.service.StorageSignedUrlService;
import com.logistics.platform.tracking.exception.PickupOtpRejectedException;
import com.logistics.platform.tracking.service.PodService;
import com.logistics.platform.tracking.service.PostgresPodService;
import com.logistics.platform.tracking.service.PostgresTrackingService;
import com.logistics.platform.tracking.service.TrackingService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * PostgreSQL-backed active trip workflow, Pickup OTP verification, Proof of Delivery
 * ledger settlement, and driver trip history service.
 */
public class PostgresDriverTripService implements DriverTripService {

    private static final String TWO_WHEELER_CATEGORY = "TWO_WHEELER";
    private static final String PICKUP_OTP_FAILED_EVENT = "PICKUP_OTP_FAILED";
    private static final BigDecimal DEFAULT_COMMISSION_PCT = new BigDecimal("15.00");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final String ACTIVE_BOOKING_STATUSES_SQL =
            "('" + BookingStatus.DRIVER_ASSIGNED.name() + "', '"
                    + BookingStatus.DRIVER_ARRIVED_PICKUP.name() + "', '"
                    + BookingStatus.LOADING.name() + "', '"
                    + BookingStatus.IN_TRANSIT.name() + "', '"
                    + BookingStatus.ARRIVED_DROP.name() + "')";
    private static final String TERMINAL_BOOKING_STATUSES_SQL =
            "('" + BookingStatus.COMPLETED.name() + "', '"
                    + BookingStatus.CANCELLED_BY_DRIVER.name() + "', '"
                    + BookingStatus.EXPIRED.name() + "')";

    private final JdbcTemplate jdbc;
    private final TrackingService trackingService;
    private final PodService podService;

    public PostgresDriverTripService(DataSource dataSource) {
        this(new JdbcTemplate(dataSource), null);
    }

    public PostgresDriverTripService(DataSource dataSource, StorageSignedUrlService storageSignedUrlService) {
        this(new JdbcTemplate(dataSource), storageSignedUrlService);
    }

    public PostgresDriverTripService(
            DataSource dataSource,
            StorageSignedUrlService storageSignedUrlService,
            TrackingService trackingService
    ) {
        this(new JdbcTemplate(dataSource), storageSignedUrlService, trackingService);
    }

    public PostgresDriverTripService(
            DataSource dataSource,
            TrackingService trackingService,
            PodService podService
    ) {
        this(new JdbcTemplate(dataSource), trackingService, podService);
    }

    public PostgresDriverTripService(JdbcTemplate jdbc) {
        this(jdbc, null);
    }

    public PostgresDriverTripService(JdbcTemplate jdbc, StorageSignedUrlService storageSignedUrlService) {
        this(jdbc, storageSignedUrlService, new PostgresTrackingService(jdbc));
    }

    public PostgresDriverTripService(
            JdbcTemplate jdbc,
            StorageSignedUrlService storageSignedUrlService,
            TrackingService trackingService
    ) {
        this(jdbc, trackingService, new PostgresPodService(jdbc, storageSignedUrlService));
    }

    public PostgresDriverTripService(
            JdbcTemplate jdbc,
            TrackingService trackingService,
            PodService podService
    ) {
        this.jdbc = jdbc;
        this.trackingService = trackingService;
        this.podService = podService;
    }

    @Override
    @Transactional(readOnly = true)
    public DriverActiveTripDto getActiveTrip(UUID authenticatedUserId) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        List<TripHeaderRow> rows = jdbc.query(
                tripHeaderSelectSql("WHERE b.driver_id = ? AND b.status IN " + ACTIVE_BOOKING_STATUSES_SQL)
                        + " ORDER BY b.started_at DESC NULLS LAST, b.updated_at DESC LIMIT 1",
                this::mapTripHeaderRow,
                driverId
        );
        if (rows.isEmpty()) {
            return null;
        }
        return buildActiveTripDto(rows.getFirst());
    }

    @Override
    @Transactional(noRollbackFor = PickupOtpRejectedException.class)
    public DriverActiveTripDto transitionTrip(UUID authenticatedUserId, UUID tripId, TripTransitionRequest request) {
        trackingService.transitionTrip(
                tripId,
                new com.logistics.platform.tracking.dto.TripTransitionRequest(
                        request.nextStatus(),
                        request.pickupCode(),
                        request.reason(),
                        request.latitude(),
                        request.longitude()
                ),
                authenticatedUserId
        );
        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        return loadTripByIdForDriver(tripId, driverId);
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentUploadUrlResponse createPodUploadUrl(
            UUID authenticatedUserId,
            UUID tripId,
            PodUploadUrlRequest request
    ) {
        return podService.createPodUploadUrl(authenticatedUserId, tripId, request);
    }

    @Override
    @Transactional
    public DriverTripHistoryItemDto submitProofOfDelivery(
            UUID authenticatedUserId,
            UUID tripId,
            SubmitPodRequest request
    ) {
        return podService.submitProofOfDelivery(authenticatedUserId, tripId, request);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DriverTripHistoryItemDto> getTripHistory(UUID authenticatedUserId, String statusFilter, String query) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        String cleanStatus = trimToNull(statusFilter);
        String normalizedStatus = cleanStatus != null && !"ALL".equalsIgnoreCase(cleanStatus)
                ? cleanStatus.toUpperCase(Locale.ROOT)
                : null;
        String cleanQuery = trimToNull(query);
        String lowerQuery = cleanQuery != null ? cleanQuery.toLowerCase(Locale.ROOT) : null;

        List<HistoryRow> rows = jdbc.query(
                historySelectSql("WHERE b.driver_id = ? AND b.status IN " + TERMINAL_BOOKING_STATUSES_SQL)
                        + " ORDER BY COALESCE(b.completed_at, b.cancelled_at, b.updated_at) DESC",
                this::mapHistoryRow,
                driverId
        );

        return rows.stream()
                .map(this::toHistoryItemDto)
                .filter(item -> normalizedStatus == null || normalizedStatus.equals(item.status()))
                .filter(item -> lowerQuery == null
                        || (item.bookingNumber() != null && item.bookingNumber().toLowerCase(Locale.ROOT).contains(lowerQuery))
                        || (item.pickupArea() != null && item.pickupArea().toLowerCase(Locale.ROOT).contains(lowerQuery))
                        || (item.dropArea() != null && item.dropArea().toLowerCase(Locale.ROOT).contains(lowerQuery)))
                .toList();
    }

    private DriverActiveTripDto loadTripByIdForDriver(UUID tripId, UUID driverId) {
        TripHeaderRow header = loadTripHeaderByIdForDriver(tripId, driverId);
        return buildActiveTripDto(header);
    }

    private TripHeaderRow loadTripHeaderByIdForDriver(UUID tripId, UUID driverId) {
        List<TripHeaderRow> rows = jdbc.query(
                tripHeaderSelectSql("WHERE b.id = ? AND b.driver_id = ?"),
                this::mapTripHeaderRow,
                tripId,
                driverId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Trip not found: " + tripId);
        }
        return rows.getFirst();
    }

    private DriverActiveTripDto buildActiveTripDto(TripHeaderRow header) {
        List<DriverOfferStopDto> stops = loadStopsForBooking(header.bookingId());
        Map<String, Instant> stageTimestamps = loadStageTimestamps(header.bookingId(), header.startedAt());

        String effectiveStatus = header.bookingStatus();
        if (BookingStatus.DRIVER_ASSIGNED.name().equals(effectiveStatus)
                && stageTimestamps.containsKey(TripStateMachine.HEADING_TO_PICKUP)) {
            effectiveStatus = TripStateMachine.HEADING_TO_PICKUP;
        }

        List<String> allowedTransitions = TripStateMachine.allowedTransitionsFor(effectiveStatus);
        BigDecimal fare = header.estimatedFareInr() != null ? header.estimatedFareInr() : BigDecimal.ZERO;
        BigDecimal driverPayout = computeDriverPayout(fare, header.platformCommissionPct());
        String paymentMethod = header.paymentMethod() != null ? header.paymentMethod() : "RAZORPAY_UPI";
        BigDecimal collectCash = resolveCollectCashInr(paymentMethod, header.paymentAmountInr(), fare);

        return new DriverActiveTripDto(
                header.bookingId(),
                header.bookingNumber(),
                effectiveStatus,
                allowedTransitions,
                TWO_WHEELER_CATEGORY,
                header.twoWheelerType(),
                header.city(),
                header.goodsDescription(),
                header.estimatedWeightKg(),
                header.estimatedDistanceKm(),
                header.estimatedDurationMin(),
                fare,
                driverPayout,
                paymentMethod,
                collectCash,
                header.currency(),
                header.startedAt(),
                header.pickupOtpVerifiedAt(),
                stageTimestamps,
                stops
        );
    }

    private Map<String, Instant> loadStageTimestamps(UUID bookingId, Instant startedAt) {
        Map<String, Instant> timestamps = new LinkedHashMap<>();
        if (startedAt != null) {
            timestamps.put("acceptedAt", startedAt);
        }

        List<StageTimestampRow> historyRows = jdbc.query(
                "SELECT to_status::TEXT AS stage_key, created_at AS stage_time " +
                        "FROM public.booking_status_history WHERE booking_id = ? ORDER BY created_at ASC",
                (rs, i) -> new StageTimestampRow(rs.getString("stage_key"), toInstant(rs.getTimestamp("stage_time"))),
                bookingId
        );
        for (StageTimestampRow row : historyRows) {
            if (row.stageTime() != null) {
                timestamps.putIfAbsent(row.stageKey(), row.stageTime());
                if (BookingStatus.DRIVER_ASSIGNED.name().equals(row.stageKey())) {
                    timestamps.putIfAbsent("acceptedAt", row.stageTime());
                }
            }
        }

        List<StageTimestampRow> trackingRows = jdbc.query(
                "SELECT event_type AS stage_key, recorded_at AS stage_time " +
                        "FROM public.trip_tracking_events WHERE booking_id = ? ORDER BY recorded_at ASC",
                (rs, i) -> new StageTimestampRow(rs.getString("stage_key"), toInstant(rs.getTimestamp("stage_time"))),
                bookingId
        );
        for (StageTimestampRow row : trackingRows) {
            if (row.stageTime() != null && !PICKUP_OTP_FAILED_EVENT.equals(row.stageKey())) {
                timestamps.putIfAbsent(row.stageKey(), row.stageTime());
            }
        }
        return timestamps;
    }

    private String resolveEffectiveStatus(UUID bookingId, String dbStatus) {
        if (!BookingStatus.DRIVER_ASSIGNED.name().equals(dbStatus)) {
            return dbStatus;
        }
        Long headingEvents = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.trip_tracking_events WHERE booking_id = ? AND event_type = ?",
                Long.class,
                bookingId,
                TripStateMachine.HEADING_TO_PICKUP
        );
        return headingEvents != null && headingEvents > 0
                ? TripStateMachine.HEADING_TO_PICKUP
                : dbStatus;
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

    private String tripHeaderSelectSql(String whereClause) {
        return "SELECT b.id AS booking_id, " +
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
                whereClause;
    }

    private TripHeaderRow mapTripHeaderRow(ResultSet rs, int i) throws SQLException {
        return new TripHeaderRow(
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

    private String historySelectSql(String whereClause) {
        return "SELECT b.id AS booking_id, " +
                "b.booking_number, " +
                "b.status::TEXT AS booking_status, " +
                "COALESCE(sz.city, 'Bengaluru') AS city, " +
                "b.goods_description, " +
                "b.estimated_weight_kg, " +
                "b.estimated_distance_km, " +
                "COALESCE(b.final_amount_inr, b.quoted_amount_inr, 0.00) AS final_fare_inr, " +
                "COALESCE(pr.platform_commission_pct, 15.00) AS platform_commission_pct, " +
                "pay.payment_method, " +
                "pay.amount_inr AS payment_amount_inr, " +
                "b.currency, " +
                "COALESCE(b.completed_at, b.cancelled_at, b.updated_at) AS completed_at, " +
                "b.cancellation_reason, " +
                "dpod.recipient_name AS pod_recipient_name, " +
                "dpod.handover_reference AS pod_handover_reference, " +
                "dpod.photo_storage_path AS pod_photo_path, " +
                "dpod.signature_storage_path AS pod_signature_path, " +
                "dpod.cash_collected_confirmed AS pod_cash_confirmed, " +
                "dpod.cash_collected_inr AS pod_cash_collected_inr, " +
                "dpod.delivered_at AS pod_delivered_at " +
                "FROM public.bookings b " +
                "LEFT JOIN public.service_zones sz ON sz.id = b.service_zone_id " +
                "LEFT JOIN public.fare_breakdowns fb ON fb.booking_id = b.id " +
                "LEFT JOIN public.pricing_rules pr ON pr.id = fb.pricing_rule_id " +
                "LEFT JOIN public.delivery_proofs dpod ON dpod.booking_id = b.id " +
                "LEFT JOIN LATERAL (" +
                "    SELECT p.payment_method::TEXT AS payment_method, p.amount_inr " +
                "    FROM public.payments p " +
                "    WHERE p.booking_id = b.id " +
                "    ORDER BY p.created_at DESC LIMIT 1" +
                ") pay ON TRUE " +
                whereClause;
    }

    private HistoryRow mapHistoryRow(ResultSet rs, int i) throws SQLException {
        return new HistoryRow(
                rs.getObject("booking_id", UUID.class),
                rs.getString("booking_number"),
                rs.getString("booking_status"),
                rs.getString("city"),
                rs.getString("goods_description"),
                rs.getBigDecimal("estimated_weight_kg"),
                rs.getBigDecimal("estimated_distance_km"),
                rs.getBigDecimal("final_fare_inr"),
                rs.getBigDecimal("platform_commission_pct"),
                rs.getString("payment_method"),
                rs.getBigDecimal("payment_amount_inr"),
                rs.getString("currency"),
                toInstant(rs.getTimestamp("completed_at")),
                rs.getString("cancellation_reason"),
                rs.getString("pod_recipient_name"),
                rs.getString("pod_handover_reference"),
                rs.getString("pod_photo_path"),
                rs.getString("pod_signature_path"),
                (Boolean) rs.getObject("pod_cash_confirmed"),
                rs.getBigDecimal("pod_cash_collected_inr"),
                toInstant(rs.getTimestamp("pod_delivered_at"))
        );
    }

    private DriverTripHistoryItemDto toHistoryItemDto(HistoryRow row) {
        List<DriverOfferStopDto> stops = loadStopsForBooking(row.bookingId());
        DriverOfferStopDto pickupStop = stops.stream()
                .filter(s -> "PICKUP".equals(s.stopType()))
                .findFirst()
                .orElse(stops.isEmpty() ? null : stops.getFirst());
        DriverOfferStopDto dropStop = stops.stream()
                .filter(s -> "DROP".equals(s.stopType()))
                .reduce((first, second) -> second)
                .orElse(stops.size() > 1 ? stops.getLast() : null);

        boolean cancelled = BookingStatus.CANCELLED_BY_DRIVER.name().equals(row.bookingStatus())
                || BookingStatus.EXPIRED.name().equals(row.bookingStatus());
        BigDecimal finalFare = cancelled ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : row.finalFareInr();
        BigDecimal payout = cancelled ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : computeDriverPayout(finalFare, row.platformCommissionPct());
        String paymentMethod = row.paymentMethod() != null ? row.paymentMethod() : "RAZORPAY_UPI";
        BigDecimal collectCash = cancelled ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : resolveCollectCashInr(paymentMethod, row.paymentAmountInr(), finalFare);

        PodSummaryDto pod = row.podHandoverReference() != null || row.podRecipientName() != null
                ? new PodSummaryDto(
                        row.podRecipientName(),
                        row.podHandoverReference(),
                        extractFileName(row.podPhotoPath()),
                        row.podPhotoPath(),
                        row.podSignaturePath(),
                        Boolean.TRUE.equals(row.podCashConfirmed()),
                        row.podCashCollectedInr() != null ? row.podCashCollectedInr() : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                        row.podDeliveredAt()
                )
                : null;

        return new DriverTripHistoryItemDto(
                row.bookingId(),
                row.bookingNumber(),
                row.bookingStatus(),
                TWO_WHEELER_CATEGORY,
                row.city(),
                summarizeStopArea(pickupStop, "Pickup"),
                summarizeStopArea(dropStop, "Drop"),
                row.goodsDescription(),
                row.estimatedWeightKg(),
                row.estimatedDistanceKm(),
                finalFare,
                payout,
                paymentMethod,
                collectCash,
                row.currency(),
                row.completedAt(),
                row.cancellationReason(),
                pod
        );
    }

    private static String resolvePodPhotoPath(UUID userId, UUID tripId, SubmitPodRequest request) {
        String storagePath = trimToNull(request.photoStoragePath());
        if (storagePath != null) {
            return storagePath;
        }
        String photoName = trimToNull(request.photoName());
        if (photoName == null) {
            return null;
        }
        String safeName = photoName.replaceAll("[^a-zA-Z0-9._-]", "_");
        return userId + "/pod-" + tripId + "-" + safeName;
    }

    private static String resolvePodSignaturePath(UUID userId, UUID tripId, SubmitPodRequest request) {
        String storagePath = trimToNull(request.signatureStoragePath());
        if (storagePath != null) {
            return storagePath;
        }
        if (trimToNull(request.signatureDataUrl()) != null) {
            return userId + "/pod-" + tripId + "-signature.png";
        }
        return null;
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

    private static String extractFileName(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        int idx = path.lastIndexOf('/');
        return idx >= 0 ? path.substring(idx + 1) : path;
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

    private record StageTimestampRow(String stageKey, Instant stageTime) {
    }

    private record TripHeaderRow(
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

    private record HistoryRow(
            UUID bookingId,
            String bookingNumber,
            String bookingStatus,
            String city,
            String goodsDescription,
            BigDecimal estimatedWeightKg,
            BigDecimal estimatedDistanceKm,
            BigDecimal finalFareInr,
            BigDecimal platformCommissionPct,
            String paymentMethod,
            BigDecimal paymentAmountInr,
            String currency,
            Instant completedAt,
            String cancellationReason,
            String podRecipientName,
            String podHandoverReference,
            String podPhotoPath,
            String podSignaturePath,
            Boolean podCashConfirmed,
            BigDecimal podCashCollectedInr,
            Instant podDeliveredAt
    ) {
    }
}
