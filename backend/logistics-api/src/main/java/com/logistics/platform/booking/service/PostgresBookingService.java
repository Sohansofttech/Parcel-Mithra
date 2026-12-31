package com.logistics.platform.booking.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.logistics.platform.booking.dto.BookingResponse;
import com.logistics.platform.booking.dto.BookingResponse.BookingStopView;
import com.logistics.platform.booking.dto.BookingResponse.FareBreakdownView;
import com.logistics.platform.booking.dto.BookingStopRequest;
import com.logistics.platform.booking.dto.CreateBookingRequest;
import com.logistics.platform.booking.dto.CustomerBookingTrackingDto;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.constants.TwoWheelerCategory;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.common.response.PageResponse;
import com.logistics.platform.dispatch.service.DispatchService;
import com.logistics.platform.notification.service.CustomerNotificationService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * PostgreSQL-backed customer booking service with idempotency, row-level quote locking,
 * route coordinate verification, and immutable fare breakdown persistence.
 */
public class PostgresBookingService implements BookingService {

    private static final String CREATE_BOOKING_PATH = ApiConstants.API_V1_PREFIX + "/customers/bookings";
    private static final double COORDINATE_TOLERANCE = 1e-5;
    private static final int MAX_PAGE_SIZE = 50;
    private static final DateTimeFormatter BOOKING_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);
    private static final Set<String> CANCELLABLE_STATUSES = Set.of(
            BookingStatus.DRAFT.name(),
            BookingStatus.REQUESTED.name(),
            BookingStatus.SEARCHING_DRIVER.name()
    );

    private static final Set<String> PICKUP_OTP_ELIGIBLE_STATUSES = Set.of(
            BookingStatus.DRIVER_ASSIGNED.name(),
            BookingStatus.DRIVER_ARRIVED_PICKUP.name()
    );
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private final JdbcTemplate jdbc;
    private final ObjectMapper responseMapper;
    private final ObjectMapper canonicalHashMapper;
    private final DispatchService dispatchService;

    public PostgresBookingService(DataSource dataSource, ObjectMapper objectMapper) {
        this(new JdbcTemplate(dataSource), objectMapper, null);
    }

    public PostgresBookingService(DataSource dataSource, ObjectMapper objectMapper, DispatchService dispatchService) {
        this(new JdbcTemplate(dataSource), objectMapper, dispatchService);
    }

    public PostgresBookingService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this(jdbc, objectMapper, null);
    }

    public PostgresBookingService(JdbcTemplate jdbc, ObjectMapper objectMapper, DispatchService dispatchService) {
        this.jdbc = jdbc;
        this.responseMapper = objectMapper;
        this.dispatchService = dispatchService;
        this.canonicalHashMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .setSerializationInclusion(JsonInclude.Include.ALWAYS);
    }

    @Override
    @Transactional
    public BookingCreationResult createBooking(CreateBookingRequest request, UUID authenticatedUserId) {
        if (request.estimatedWeightKg() != null
                && request.estimatedWeightKg().compareTo(TwoWheelerCategory.MAX_PAYLOAD_KG) > 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "PAYLOAD_LIMIT_EXCEEDED",
                    "Estimated weight cannot exceed 50.00 kg for two-wheeler delivery."
            );
        }

        UUID customerId = resolveCustomerProfileId(authenticatedUserId);
        String scopedKey = sha256Hex(authenticatedUserId + ":" + CREATE_BOOKING_PATH + ":" + request.idempotencyKey().trim());
        String requestHash = sha256Hex(serializeCanonicalRequest(request));

        BookingCreationResult replay = acquireOrReplayIdempotency(scopedKey, authenticatedUserId, requestHash);
        if (replay != null) {
            return replay;
        }

        QuoteSnapshot quote = lockAndLoadQuote(request.quoteId(), customerId);
        validateQuoteForBooking(quote, request);

        String bookingNumber = generateBookingNumber();
        String goodsDescription = trimToNull(request.goodsDescription());
        Timestamp scheduledTs = request.scheduledAt() != null ? Timestamp.from(request.scheduledAt()) : null;

        PersistedBookingHeader header;
        try {
            header = jdbc.queryForObject(
                    "INSERT INTO public.bookings (" +
                    "booking_number, customer_id, vehicle_category_id, service_zone_id, price_quote_id, " +
                    "status, goods_description, estimated_weight_kg, estimated_distance_km, " +
                    "estimated_duration_min, quoted_amount_inr, currency, scheduled_at, idempotency_key" +
                    ") VALUES (?, ?, ?, ?, ?, 'REQUESTED'::public.booking_status, ?, ?, ?, ?, ?, ?, ?, ?) " +
                    "RETURNING id, created_at",
                    (rs, i) -> new PersistedBookingHeader(
                            rs.getObject("id", UUID.class),
                            toInstant(rs.getTimestamp("created_at"))
                    ),
                    bookingNumber,
                    customerId,
                    quote.vehicleCategoryId(),
                    quote.serviceZoneId(),
                    quote.id(),
                    goodsDescription,
                    request.estimatedWeightKg(),
                    quote.distanceKm(),
                    quote.durationMin(),
                    quote.estimatedTotalInr(),
                    quote.currency(),
                    scheduledTs,
                    scopedKey
            );
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "QUOTE_ALREADY_USED",
                    "This price quote has already been used for a booking."
            );
        }

        BookingStopView pickupStop = insertStop(header.id(), "PICKUP", 0, request.pickup());
        BookingStopView dropStop = insertStop(header.id(), "DROP", 1, request.drop());

        jdbc.update(
                "INSERT INTO public.fare_breakdowns (" +
                "booking_id, pricing_rule_id, base_fare_inr, distance_fare_inr, waiting_charge_inr, " +
                "surge_charge_inr, minimum_fare_adjustment_inr, discount_inr, tax_inr, total_inr, currency" +
                ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                header.id(),
                quote.pricingRuleId(),
                quote.baseFareInr(),
                quote.distanceFareInr(),
                quote.waitingChargeInr(),
                quote.surgeChargeInr(),
                quote.minimumFareAdjustmentInr(),
                quote.discountInr(),
                quote.taxInr(),
                quote.estimatedTotalInr(),
                quote.currency()
        );

        jdbc.update(
                "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                "VALUES (?, NULL, 'REQUESTED'::public.booking_status, ?, ?)",
                header.id(),
                authenticatedUserId,
                "Booking created from price quote"
        );

        FareBreakdownView fareView = new FareBreakdownView(
                quote.baseFareInr(),
                quote.distanceFareInr(),
                quote.waitingChargeInr(),
                quote.surgeChargeInr(),
                quote.minimumFareAdjustmentInr(),
                quote.discountInr(),
                quote.taxInr(),
                quote.estimatedTotalInr(),
                quote.currency()
        );

        BookingResponse response = new BookingResponse(
                header.id(),
                bookingNumber,
                BookingStatus.REQUESTED.name(),
                quote.id(),
                quote.vehicleCategory(),
                quote.serviceZoneId(),
                goodsDescription,
                request.estimatedWeightKg(),
                quote.distanceKm(),
                quote.durationMin(),
                quote.estimatedTotalInr(),
                quote.currency(),
                request.scheduledAt(),
                List.of(pickupStop, dropStop),
                fareView,
                header.createdAt()
        );

        int createdStatus = HttpStatus.CREATED.value();
        jdbc.update(
                "UPDATE public.idempotency_keys SET response_status = ?, response_body = ?::jsonb WHERE idempotency_key = ?",
                createdStatus,
                serializeResponse(response),
                scopedKey
        );

        CustomerNotificationService.insertInApp(
                jdbc, authenticatedUserId, header.id(), "BOOKING",
                "Booking Created — " + bookingNumber,
                "Your two-wheeler delivery booking " + bookingNumber + " has been created. Complete payment or confirm Cash on Delivery to begin partner dispatch."
        );
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "booking:created:" + header.id(),
                        "BOOKING_CREATED",
                        com.logistics.platform.events.AdminEventCategory.BOOKINGS,
                        authenticatedUserId,
                        "CUSTOMER",
                        header.id(),
                        "BOOKING",
                        header.id(),
                        "New Booking — " + bookingNumber,
                        "Customer placed a " + quote.vehicleCategory() + " booking (" + bookingNumber + ") worth INR " + quote.estimatedTotalInr() + ".",
                        "/super-admin/bookings",
                        Map.of("bookingNumber", bookingNumber, "category", quote.vehicleCategory())
                )
        );

        return new BookingCreationResult(createdStatus, response);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingResponse getCustomerBooking(UUID bookingId, UUID authenticatedUserId) {
        UUID customerId = resolveCustomerProfileId(authenticatedUserId);
        List<BookingResponse> rows = jdbc.query(
                bookingSelectSql("WHERE b.id = ? AND b.customer_id = ?"),
                this::mapBookingHeader,
                bookingId,
                customerId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        return enrichStopsAndFare(rows.getFirst());
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerBookingTrackingDto getCustomerBookingTracking(UUID bookingId, UUID authenticatedUserId) {
        UUID customerId = resolveCustomerProfileId(authenticatedUserId);
        List<CustomerBookingTrackingDto> rows = jdbc.query(
                "SELECT b.id, b.booking_number, b.status::TEXT AS status, vc.code::TEXT AS vehicle_category, " +
                "b.estimated_duration_min, b.estimated_distance_km, " +
                "dp_p.full_name AS agent_name, dp_p.phone AS agent_phone, v.registration_number AS vehicle_reg, " +
                "ps.address_line AS pickup_address, ps.latitude AS pickup_lat, ps.longitude AS pickup_lng, " +
                "ds.address_line AS drop_address, ds.latitude AS drop_lat, ds.longitude AS drop_lng, " +
                "tl.latitude AS current_lat, tl.longitude AS current_lng, tl.speed_kmph, tl.recorded_at AS last_ping_at " +
                "FROM public.bookings b " +
                "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " +
                "LEFT JOIN public.driver_profiles dp ON dp.id = b.driver_id " +
                "LEFT JOIN public.profiles dp_p ON dp_p.id = dp.user_id " +
                "LEFT JOIN public.vehicles v ON v.id = b.vehicle_id " +
                "LEFT JOIN LATERAL (SELECT address_line, latitude, longitude FROM public.booking_stops WHERE booking_id = b.id AND stop_type = 'PICKUP' ORDER BY sequence_order ASC LIMIT 1) ps ON TRUE " +
                "LEFT JOIN LATERAL (SELECT address_line, latitude, longitude FROM public.booking_stops WHERE booking_id = b.id AND stop_type = 'DROP' ORDER BY sequence_order DESC LIMIT 1) ds ON TRUE " +
                "LEFT JOIN LATERAL (SELECT latitude, longitude, speed_kmph, recorded_at FROM public.trip_locations WHERE booking_id = b.id ORDER BY recorded_at DESC LIMIT 1) tl ON TRUE " +
                "WHERE b.id = ? AND b.customer_id = ?",
                (rs, i) -> {
                    Instant lastPing = toInstant(rs.getTimestamp("last_ping_at"));
                    boolean activeTrip = Set.of(
                            "DRIVER_ASSIGNED", "DRIVER_ARRIVED_PICKUP", "LOADING", "IN_TRANSIT", "ARRIVED_DROP"
                    ).contains(rs.getString("status"));
                    boolean stale = activeTrip && (lastPing == null || lastPing.isBefore(Instant.now().minusSeconds(600)));
                    return new CustomerBookingTrackingDto(
                            rs.getObject("id", UUID.class),
                            rs.getString("booking_number"),
                            rs.getString("status"),
                            rs.getString("vehicle_category"),
                            rs.getString("agent_name"),
                            maskPhone(rs.getString("agent_phone")),
                            maskRegistration(rs.getString("vehicle_reg")),
                            rs.getString("pickup_address"),
                            (Double) rs.getObject("pickup_lat"),
                            (Double) rs.getObject("pickup_lng"),
                            rs.getString("drop_address"),
                            (Double) rs.getObject("drop_lat"),
                            (Double) rs.getObject("drop_lng"),
                            (Double) rs.getObject("current_lat"),
                            (Double) rs.getObject("current_lng"),
                            rs.getBigDecimal("speed_kmph"),
                            (Integer) rs.getObject("estimated_duration_min"),
                            rs.getBigDecimal("estimated_distance_km"),
                            lastPing,
                            stale,
                            "POLLING",
                            15
                    );
                },
                bookingId,
                customerId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        return rows.getFirst();
    }

    private static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() < 4) {
            return "****";
        }
        return "******" + digits.substring(digits.length() - 4);
    }

    private static String maskRegistration(String reg) {
        if (reg == null || reg.isBlank()) {
            return null;
        }
        String trimmed = reg.trim().toUpperCase(Locale.ROOT);
        if (trimmed.length() <= 4) {
            return trimmed;
        }
        return "****" + trimmed.substring(trimmed.length() - 4);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> listCustomerBookings(UUID authenticatedUserId, int page, int size) {
        UUID customerId = resolveCustomerProfileId(authenticatedUserId);
        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? 20 : Math.min(size, MAX_PAGE_SIZE);

        Long totalObj = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.bookings WHERE customer_id = ?",
                Long.class,
                customerId
        );
        long total = totalObj != null ? totalObj : 0L;

        List<BookingResponse> headers = jdbc.query(
                bookingSelectSql("WHERE b.customer_id = ?") + " ORDER BY b.created_at DESC LIMIT ? OFFSET ?",
                this::mapBookingHeader,
                customerId,
                safeSize,
                safePage * safeSize
        );
        List<BookingResponse> items = headers.stream().map(this::enrichStopsAndFare).toList();
        int totalPages = safeSize > 0 ? (int) Math.ceil((double) total / safeSize) : 0;
        return new PageResponse<>(items, safePage, safeSize, total, totalPages, safePage + 1 < totalPages, safePage > 0);
    }

    @Override
    @Transactional
    public BookingResponse cancelCustomerBooking(UUID bookingId, String reason, UUID authenticatedUserId) {
        UUID customerId = resolveCustomerProfileId(authenticatedUserId);
        List<BookingStatusRow> rows = jdbc.query(
                "SELECT id, status::TEXT AS status FROM public.bookings WHERE id = ? AND customer_id = ? FOR UPDATE",
                (rs, i) -> new BookingStatusRow(rs.getObject("id", UUID.class), rs.getString("status")),
                bookingId,
                customerId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        String currentStatus = rows.getFirst().status();
        if (!CANCELLABLE_STATUSES.contains(currentStatus)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "BOOKING_NOT_CANCELLABLE",
                    "Booking in status " + currentStatus + " cannot be cancelled by the customer."
            );
        }

        String cleanReason = trimToNull(reason);
        jdbc.update(
                "UPDATE public.bookings SET status = 'CANCELLED_BY_CUSTOMER'::public.booking_status, " +
                "cancelled_at = NOW(), cancellation_reason = ? WHERE id = ?",
                cleanReason,
                bookingId
        );
        jdbc.update(
                "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                "VALUES (?, ?::public.booking_status, 'CANCELLED_BY_CUSTOMER'::public.booking_status, ?, ?)",
                bookingId,
                currentStatus,
                authenticatedUserId,
                cleanReason != null ? cleanReason : "Cancelled by customer"
        );

        CustomerNotificationService.insertInApp(
                jdbc, authenticatedUserId, bookingId, "BOOKING",
                "Booking Cancelled",
                "Your booking has been cancelled." + (cleanReason != null ? " Reason: " + cleanReason : "")
        );
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                new com.logistics.platform.events.OperationalEventRequest(
                        "booking:cancelled:customer:" + bookingId,
                        "BOOKING_CANCELLED_BY_CUSTOMER",
                        com.logistics.platform.events.AdminEventCategory.BOOKINGS,
                        "WARNING",
                        authenticatedUserId,
                        "CUSTOMER",
                        bookingId,
                        "BOOKING",
                        bookingId,
                        "Customer Cancelled Booking",
                        "Booking " + bookingId + " was cancelled by the customer." + (cleanReason != null ? " Reason: " + cleanReason : ""),
                        "/super-admin/bookings",
                        cleanReason != null ? Map.of("reason", cleanReason) : Map.of()
                )
        );

        return getCustomerBooking(bookingId, authenticatedUserId);
    }

    @Override
    @Transactional
    public PickupOtpIssuedResponse generatePickupOtp(UUID bookingId, UUID authenticatedUserId) {
        UUID customerId = resolveCustomerProfileId(authenticatedUserId);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, booking_number, status::TEXT AS status, driver_id " +
                "FROM public.bookings WHERE id = ? AND customer_id = ? FOR UPDATE",
                bookingId,
                customerId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        Map<String, Object> booking = rows.getFirst();
        String status = String.valueOf(booking.get("status"));
        if (!PICKUP_OTP_ELIGIBLE_STATUSES.contains(status) || booking.get("driver_id") == null) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "PICKUP_OTP_NOT_ELIGIBLE",
                    "Pickup OTP is available only after a delivery partner is assigned and before pickup."
            );
        }

        String bookingNumber = String.valueOf(booking.get("booking_number"));
        String otp = String.format(Locale.ROOT, "%04d", 1000 + SECURE_RANDOM.nextInt(9000));
        String otpHash = sha256Hex(otp);

        jdbc.update(
                "UPDATE public.bookings SET pickup_otp_hash = ? WHERE id = ?",
                otpHash,
                bookingId
        );

        CustomerNotificationService.insertInApp(
                jdbc,
                authenticatedUserId,
                bookingId,
                "PICKUP_OTP",
                "Pickup verification code for " + bookingNumber,
                "Share Pickup Code " + otp + " with your delivery partner when they arrive at pickup."
        );

        return new PickupOtpIssuedResponse(
                bookingId,
                bookingNumber,
                "PICKUP",
                otp,
                Instant.now().plusSeconds(3600)
        );
    }

    private BookingCreationResult acquireOrReplayIdempotency(String scopedKey, UUID userId, String requestHash) {
        jdbc.update(
                "INSERT INTO public.idempotency_keys (idempotency_key, user_id, request_path, request_hash, expires_at) " +
                "VALUES (?, ?, ?, ?, NOW() + INTERVAL '24 hours') ON CONFLICT (idempotency_key) DO NOTHING",
                scopedKey,
                userId,
                CREATE_BOOKING_PATH,
                requestHash
        );

        List<IdempotencyRow> rows = jdbc.query(
                "SELECT request_hash, response_status, response_body::TEXT AS response_body, " +
                "(expires_at <= NOW()) AS expired " +
                "FROM public.idempotency_keys WHERE idempotency_key = ? FOR UPDATE",
                (rs, i) -> new IdempotencyRow(
                        rs.getString("request_hash"),
                        (Integer) rs.getObject("response_status"),
                        rs.getString("response_body"),
                        rs.getBoolean("expired")
                ),
                scopedKey
        );

        IdempotencyRow row = rows.getFirst();
        if (row.expired()) {
            if (row.responseStatus() != null) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "IDEMPOTENCY_KEY_EXPIRED",
                        "Idempotency key has expired; provide a new idempotency key."
                );
            }
            List<UUID> existingBookings = jdbc.query(
                    "SELECT id FROM public.bookings WHERE idempotency_key = ?",
                    (rs, i) -> rs.getObject("id", UUID.class),
                    scopedKey
            );
            if (!existingBookings.isEmpty()) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "IDEMPOTENCY_KEY_EXPIRED",
                        "Idempotency key has expired and was already used by an existing booking."
                );
            }
            jdbc.update(
                    "UPDATE public.idempotency_keys SET request_hash = ?, expires_at = NOW() + INTERVAL '24 hours', " +
                    "created_at = NOW() WHERE idempotency_key = ?",
                    requestHash,
                    scopedKey
            );
            return null;
        }

        if (row.responseStatus() != null) {
            if (!requestHash.equals(row.requestHash())) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "IDEMPOTENCY_KEY_CONFLICT",
                        "Idempotency key was already used with a different booking payload."
                );
            }
            return new BookingCreationResult(row.responseStatus(), deserializeResponse(row.responseBody()));
        }

        return null;
    }

    private QuoteSnapshot lockAndLoadQuote(UUID quoteId, UUID customerId) {
        List<QuoteSnapshot> quotes = jdbc.query(
                "SELECT pq.id, pq.customer_id, pq.pricing_rule_id, pq.vehicle_category_id, vc.code AS vehicle_category, " +
                "pq.service_zone_id, pq.pickup_latitude, pq.pickup_longitude, pq.drop_latitude, pq.drop_longitude, " +
                "pq.distance_km, pq.duration_min, pq.base_fare_inr, pq.distance_fare_inr, pq.waiting_charge_inr, " +
                "pq.surge_charge_inr, pq.minimum_fare_adjustment_inr, pq.discount_inr, pq.tax_inr, " +
                "pq.estimated_total_inr, pq.currency, (pq.expires_at <= NOW()) AS expired " +
                "FROM public.price_quotes pq " +
                "JOIN public.vehicle_categories vc ON vc.id = pq.vehicle_category_id " +
                "WHERE pq.id = ? AND pq.customer_id = ? FOR UPDATE OF pq",
                (rs, i) -> new QuoteSnapshot(
                        rs.getObject("id", UUID.class),
                        rs.getObject("customer_id", UUID.class),
                        rs.getObject("pricing_rule_id", UUID.class),
                        rs.getObject("vehicle_category_id", UUID.class),
                        rs.getString("vehicle_category"),
                        rs.getObject("service_zone_id", UUID.class),
                        (Double) rs.getObject("pickup_latitude"),
                        (Double) rs.getObject("pickup_longitude"),
                        (Double) rs.getObject("drop_latitude"),
                        (Double) rs.getObject("drop_longitude"),
                        rs.getBigDecimal("distance_km"),
                        rs.getInt("duration_min"),
                        rs.getBigDecimal("base_fare_inr"),
                        rs.getBigDecimal("distance_fare_inr"),
                        rs.getBigDecimal("waiting_charge_inr"),
                        rs.getBigDecimal("surge_charge_inr"),
                        rs.getBigDecimal("minimum_fare_adjustment_inr"),
                        rs.getBigDecimal("discount_inr"),
                        rs.getBigDecimal("tax_inr"),
                        rs.getBigDecimal("estimated_total_inr"),
                        rs.getString("currency"),
                        rs.getBoolean("expired")
                ),
                quoteId,
                customerId
        );
        if (quotes.isEmpty()) {
            throw new ResourceNotFoundException("Price quote not found for customer.");
        }
        return quotes.getFirst();
    }

    private void validateQuoteForBooking(QuoteSnapshot quote, CreateBookingRequest request) {
        if (quote.serviceZoneId() == null
                || quote.pickupLatitude() == null || quote.pickupLongitude() == null
                || quote.dropLatitude() == null || quote.dropLongitude() == null
                || quote.baseFareInr() == null || quote.distanceFareInr() == null
                || quote.surgeChargeInr() == null || quote.taxInr() == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "QUOTE_INCOMPLETE",
                    "Price quote is missing route or fare snapshot data; please generate a new quote."
            );
        }

        if (quote.expired()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "QUOTE_EXPIRED",
                    "Price quote has expired; please generate a new quote."
            );
        }

        List<UUID> usedBy = jdbc.query(
                "SELECT id FROM public.bookings WHERE price_quote_id = ?",
                (rs, i) -> rs.getObject("id", UUID.class),
                quote.id()
        );
        if (!usedBy.isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "QUOTE_ALREADY_USED",
                    "This price quote has already been used for a booking."
            );
        }

        if (!coordinatesMatch(request.pickup().latitude(), quote.pickupLatitude())
                || !coordinatesMatch(request.pickup().longitude(), quote.pickupLongitude())
                || !coordinatesMatch(request.drop().latitude(), quote.dropLatitude())
                || !coordinatesMatch(request.drop().longitude(), quote.dropLongitude())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "QUOTE_ROUTE_MISMATCH",
                    "Booking pickup and drop coordinates do not match the quoted route."
            );
        }
    }

    private BookingStopView insertStop(UUID bookingId, String stopType, int sequenceOrder, BookingStopRequest stop) {
        String addressLine = stop.addressLine().trim();
        String landmark = trimToNull(stop.landmark());
        String contactName = trimToNull(stop.contactName());
        String contactPhone = trimToNull(stop.contactPhone());
        String googlePlaceId = trimToNull(stop.googlePlaceId());

        UUID stopId = jdbc.queryForObject(
                "INSERT INTO public.booking_stops (" +
                "booking_id, stop_type, sequence_order, address_line, landmark, " +
                "contact_name, contact_phone, latitude, longitude, google_place_id" +
                ") VALUES (?, ?::public.booking_stop_type, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                UUID.class,
                bookingId,
                stopType,
                sequenceOrder,
                addressLine,
                landmark,
                contactName,
                contactPhone,
                stop.latitude(),
                stop.longitude(),
                googlePlaceId
        );

        return new BookingStopView(
                stopId,
                stopType,
                sequenceOrder,
                addressLine,
                landmark,
                contactName,
                contactPhone,
                stop.latitude(),
                stop.longitude(),
                googlePlaceId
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

    private BookingResponse enrichStopsAndFare(BookingResponse header) {
        List<BookingStopView> stops = jdbc.query(
                "SELECT id, stop_type::TEXT AS stop_type, sequence_order, address_line, landmark, " +
                "contact_name, contact_phone, latitude, longitude, google_place_id " +
                "FROM public.booking_stops WHERE booking_id = ? ORDER BY sequence_order ASC",
                (rs, i) -> new BookingStopView(
                        rs.getObject("id", UUID.class),
                        rs.getString("stop_type"),
                        rs.getInt("sequence_order"),
                        rs.getString("address_line"),
                        rs.getString("landmark"),
                        rs.getString("contact_name"),
                        rs.getString("contact_phone"),
                        rs.getDouble("latitude"),
                        rs.getDouble("longitude"),
                        rs.getString("google_place_id")
                ),
                header.bookingId()
        );
        List<FareBreakdownView> fares = jdbc.query(
                "SELECT base_fare_inr, distance_fare_inr, waiting_charge_inr, surge_charge_inr, " +
                "minimum_fare_adjustment_inr, discount_inr, tax_inr, total_inr, currency " +
                "FROM public.fare_breakdowns WHERE booking_id = ?",
                (rs, i) -> new FareBreakdownView(
                        rs.getBigDecimal("base_fare_inr"),
                        rs.getBigDecimal("distance_fare_inr"),
                        rs.getBigDecimal("waiting_charge_inr"),
                        rs.getBigDecimal("surge_charge_inr"),
                        rs.getBigDecimal("minimum_fare_adjustment_inr"),
                        rs.getBigDecimal("discount_inr"),
                        rs.getBigDecimal("tax_inr"),
                        rs.getBigDecimal("total_inr"),
                        rs.getString("currency")
                ),
                header.bookingId()
        );
        FareBreakdownView fare = fares.isEmpty() ? null : fares.getFirst();
        return new BookingResponse(
                header.bookingId(),
                header.bookingNumber(),
                header.status(),
                header.priceQuoteId(),
                header.vehicleCategory(),
                header.serviceZoneId(),
                header.goodsDescription(),
                header.estimatedWeightKg(),
                header.estimatedDistanceKm(),
                header.estimatedDurationMin(),
                header.quotedAmountInr(),
                header.currency(),
                header.scheduledAt(),
                stops,
                fare,
                header.createdAt()
        );
    }

    private String bookingSelectSql(String whereClause) {
        return "SELECT b.id, b.booking_number, b.status::TEXT AS status, b.price_quote_id, " +
                "vc.code AS vehicle_category, b.service_zone_id, b.goods_description, " +
                "b.estimated_weight_kg, b.estimated_distance_km, b.estimated_duration_min, " +
                "b.quoted_amount_inr, b.currency, b.scheduled_at, b.created_at " +
                "FROM public.bookings b " +
                "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " + whereClause;
    }

    private BookingResponse mapBookingHeader(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
        return new BookingResponse(
                rs.getObject("id", UUID.class),
                rs.getString("booking_number"),
                rs.getString("status"),
                rs.getObject("price_quote_id", UUID.class),
                rs.getString("vehicle_category"),
                rs.getObject("service_zone_id", UUID.class),
                rs.getString("goods_description"),
                rs.getBigDecimal("estimated_weight_kg"),
                rs.getBigDecimal("estimated_distance_km"),
                (Integer) rs.getObject("estimated_duration_min"),
                rs.getBigDecimal("quoted_amount_inr"),
                rs.getString("currency"),
                toInstant(rs.getTimestamp("scheduled_at")),
                List.of(),
                null,
                toInstant(rs.getTimestamp("created_at"))
        );
    }

    private String serializeCanonicalRequest(CreateBookingRequest request) {
        Map<String, Object> root = new TreeMap<>();
        root.put("drop", canonicalStopMap(request.drop()));
        root.put("estimatedWeightKg", normalizeDecimal(request.estimatedWeightKg()));
        root.put("goodsDescription", trimToNull(request.goodsDescription()));
        root.put("pickup", canonicalStopMap(request.pickup()));
        root.put("quoteId", request.quoteId().toString());
        root.put("scheduledAt", request.scheduledAt() != null
                ? DateTimeFormatter.ISO_INSTANT.format(request.scheduledAt())
                : null);
        try {
            return canonicalHashMapper.writeValueAsString(root);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize canonical booking request", ex);
        }
    }

    private Map<String, Object> canonicalStopMap(BookingStopRequest stop) {
        Map<String, Object> map = new TreeMap<>();
        map.put("addressLine", trimToNull(stop.addressLine()));
        map.put("contactName", trimToNull(stop.contactName()));
        map.put("contactPhone", trimToNull(stop.contactPhone()));
        map.put("googlePlaceId", trimToNull(stop.googlePlaceId()));
        map.put("landmark", trimToNull(stop.landmark()));
        map.put("latitude", normalizeCoordinate(stop.latitude()));
        map.put("longitude", normalizeCoordinate(stop.longitude()));
        return map;
    }

    private String serializeResponse(BookingResponse response) {
        try {
            return responseMapper.writeValueAsString(response);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize booking response", ex);
        }
    }

    private BookingResponse deserializeResponse(String json) {
        try {
            return responseMapper.readValue(json, BookingResponse.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize cached booking response", ex);
        }
    }

    private static String normalizeDecimal(BigDecimal value) {
        return value != null ? value.stripTrailingZeros().toPlainString() : null;
    }

    private static String normalizeCoordinate(Double value) {
        if (value == null) return null;
        return BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static boolean coordinatesMatch(double a, double b) {
        return Math.abs(a - b) <= COORDINATE_TOLERANCE;
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static String generateBookingNumber() {
        String datePart = BOOKING_DATE_FORMAT.format(Instant.now());
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        return "PM-" + datePart + "-" + randomPart;
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private record PersistedBookingHeader(UUID id, Instant createdAt) {
    }

    private record BookingStatusRow(UUID id, String status) {
    }

    private record IdempotencyRow(String requestHash, Integer responseStatus, String responseBody, boolean expired) {
    }

    private record QuoteSnapshot(
            UUID id,
            UUID customerId,
            UUID pricingRuleId,
            UUID vehicleCategoryId,
            String vehicleCategory,
            UUID serviceZoneId,
            Double pickupLatitude,
            Double pickupLongitude,
            Double dropLatitude,
            Double dropLongitude,
            BigDecimal distanceKm,
            int durationMin,
            BigDecimal baseFareInr,
            BigDecimal distanceFareInr,
            BigDecimal waitingChargeInr,
            BigDecimal surgeChargeInr,
            BigDecimal minimumFareAdjustmentInr,
            BigDecimal discountInr,
            BigDecimal taxInr,
            BigDecimal estimatedTotalInr,
            String currency,
            boolean expired
    ) {
    }
}
