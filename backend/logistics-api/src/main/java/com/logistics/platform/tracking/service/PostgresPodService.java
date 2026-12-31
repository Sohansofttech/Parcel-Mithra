package com.logistics.platform.tracking.service;

import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverDocumentSpec;
import com.logistics.platform.driver.dto.DriverOfferStopDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto.PodSummaryDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import com.logistics.platform.driver.service.StorageSignedUrlService;
import com.logistics.platform.driver.service.StorageSignedUrlService.SignedUploadUrl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.BadSqlGrammarException;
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
import java.util.Set;
import java.util.UUID;

/**
 * Canonical PostgreSQL-backed Proof of Delivery, trip completion, driver earnings,
 * COD settlement, and safe driver/vehicle release service.
 *
 * <p>Strictly enforces global lock order:
 * {@code bookings -> driver_profiles -> vehicles -> driver_assignments}.</p>
 */
public class PostgresPodService implements PodService {

    private static final Logger log = LoggerFactory.getLogger(PostgresPodService.class);
    private static final String TWO_WHEELER_CATEGORY = "TWO_WHEELER";
    private static final String POD_BUCKET = "booking-attachments";
    private static final BigDecimal DEFAULT_COMMISSION_PCT = new BigDecimal("15.00");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final Set<String> POD_ALLOWED_BOOKING_STATUSES = Set.of(
            BookingStatus.IN_TRANSIT.name(),
            BookingStatus.ARRIVED_DROP.name()
    );

    private final JdbcTemplate jdbc;
    private final StorageSignedUrlService storageSignedUrlService;

    public PostgresPodService(DataSource dataSource, StorageSignedUrlService storageSignedUrlService) {
        this(new JdbcTemplate(dataSource), storageSignedUrlService);
    }

    public PostgresPodService(JdbcTemplate jdbc, StorageSignedUrlService storageSignedUrlService) {
        this.jdbc = jdbc;
        this.storageSignedUrlService = storageSignedUrlService;
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentUploadUrlResponse createPodUploadUrl(
            UUID authenticatedUserId,
            UUID bookingId,
            PodUploadUrlRequest request
    ) {
        String artifactType = request.artifactType() != null
                ? request.artifactType().trim().toUpperCase(Locale.ROOT)
                : "";
        if (!"PHOTO".equals(artifactType) && !"SIGNATURE".equals(artifactType)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_POD_ARTIFACT_TYPE",
                    "POD artifactType must be PHOTO or SIGNATURE."
            );
        }
        String mimeType = request.mimeType() != null
                ? request.mimeType().trim().toLowerCase(Locale.ROOT)
                : "";
        if ("PHOTO".equals(artifactType) && !"image/jpeg".equals(mimeType) && !"image/png".equals(mimeType)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "UNSUPPORTED_FILE_TYPE",
                    "POD photo must be image/jpeg or image/png."
            );
        }
        if ("SIGNATURE".equals(artifactType) && !"image/png".equals(mimeType)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "UNSUPPORTED_FILE_TYPE",
                    "POD signature must be image/png."
            );
        }
        Long sizeBytesObj = request.sizeBytes();
        if (sizeBytesObj == null || sizeBytesObj < 1L || sizeBytesObj > DriverDocumentSpec.MAX_SIZE_BYTES) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_FILE_SIZE",
                    "File size must be between 1 byte and 5242880 bytes (5 MB)."
            );
        }
        if (storageSignedUrlService == null) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "STORAGE_NOT_CONFIGURED",
                    "Supabase Storage is not configured on this server. Set SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY."
            );
        }

        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        TripHeaderRow header = loadTripHeaderByIdForDriver(bookingId, driverId);
        if (!POD_ALLOWED_BOOKING_STATUSES.contains(header.bookingStatus())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "INVALID_TRIP_TRANSITION",
                    "POD upload is allowed only when trip is IN_TRANSIT or ARRIVED_DROP (current: " + header.bookingStatus() + ")."
            );
        }

        String ext = DriverDocumentSpec.extensionForMimeType(mimeType);
        String storagePath = authenticatedUserId + "/pod-" + bookingId + "-"
                + artifactType.toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID() + "." + ext;
        SignedUploadUrl signed = storageSignedUrlService.createSignedUploadUrl(POD_BUCKET, storagePath, mimeType);
        String resolvedPath = signed.path();

        return new DocumentUploadUrlResponse(
                null,
                artifactType,
                artifactType,
                POD_BUCKET,
                resolvedPath,
                signed.uploadUrl(),
                signed.token(),
                signed.expiresInSeconds(),
                extractFileName(resolvedPath),
                mimeType,
                sizeBytesObj,
                "READY",
                Instant.now(),
                null
        );
    }

    @Override
    @Transactional
    public DriverTripHistoryItemDto submitProofOfDelivery(
            UUID authenticatedUserId,
            UUID bookingId,
            SubmitPodRequest request
    ) {
        if (!request.hasHandoverIdentity()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_POD",
                    "Recipient name or handover reference is required for Proof of Delivery."
            );
        }
        if (!request.hasPhotoOrSignature()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_POD",
                    "Provide at least a delivery photo or recipient signature."
            );
        }

        // 1. Resolve driver profile ID without acquiring a row lock
        UUID driverId = resolveDriverProfileId(authenticatedUserId);

        // 2. Lock booking using FOR UPDATE (canonical lock order: bookings -> driver_profiles -> vehicles -> driver_assignments)
        BookingPodLockRow booking = lockBooking(bookingId);

        // 3. Validate driver ownership and permitted booking status
        if (booking.driverId() == null || !driverId.equals(booking.driverId())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "TRIP_OWNERSHIP_FORBIDDEN",
                    "You do not have permission to submit Proof of Delivery for this trip."
            );
        }
        if (!POD_ALLOWED_BOOKING_STATUSES.contains(booking.status())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "INVALID_TRIP_TRANSITION",
                    "Proof of Delivery can only be submitted when trip is IN_TRANSIT or ARRIVED_DROP (current: " + booking.status() + ")."
            );
        }

        // 4. Lock driver profile
        DriverCodLockRow driver = lockDriverProfileForPod(driverId);

        // 5. Lock assigned vehicle, if present
        if (booking.vehicleId() != null) {
            lockVehicle(booking.vehicleId());
        }

        // 6. Lock driver assignment
        jdbc.query(
                "SELECT id FROM public.driver_assignments " +
                "WHERE booking_id = ? AND driver_id = ? AND assignment_status = 'ACCEPTED' FOR UPDATE",
                (rs, i) -> rs.getObject("id", UUID.class),
                bookingId,
                driverId
        );

        // 7. Validate POD data, artifact paths, and COD confirmation
        TripHeaderRow header = loadTripHeaderByIdForDriver(bookingId, driverId);
        String paymentMethod = header.paymentMethod() != null ? header.paymentMethod() : "RAZORPAY_UPI";
        boolean isCod = "CASH_ON_DELIVERY".equals(paymentMethod);
        if (isCod && !Boolean.TRUE.equals(request.cashCollectedConfirmed())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "COD_CASH_CONFIRMATION_REQUIRED",
                    "Confirm collecting cash before completing this Cash-on-Delivery order."
            );
        }

        BigDecimal finalFareInr = header.estimatedFareInr() != null
                ? header.estimatedFareInr().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal commissionPct = header.platformCommissionPct() != null
                ? header.platformCommissionPct()
                : DEFAULT_COMMISSION_PCT;
        BigDecimal commissionInr = finalFareInr
                .multiply(commissionPct)
                .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal collectCashInr = isCod
                ? resolveCollectCashInr(paymentMethod, header.paymentAmountInr(), finalFareInr)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        String recipientName = trimToNull(request.recipientName()) != null
                ? trimToNull(request.recipientName())
                : "Recipient";
        String handoverRef = trimToNull(request.handoverReference()) != null
                ? trimToNull(request.handoverReference())
                : "POD-" + header.bookingNumber();
        String photoPath = resolvePodPhotoPath(authenticatedUserId, bookingId, request);
        String signaturePath = resolvePodSignaturePath(authenticatedUserId, bookingId, request);
        validateOwnedStoragePathIfPresent(authenticatedUserId, photoPath);
        validateOwnedStoragePathIfPresent(authenticatedUserId, signaturePath);

        // 8. Insert delivery proof
        try {
            jdbc.update(
                    "INSERT INTO public.delivery_proofs (" +
                    "booking_id, driver_id, recipient_name, handover_reference, " +
                    "photo_storage_bucket, photo_storage_path, signature_storage_path, " +
                    "cash_collected_confirmed, cash_collected_inr, delivered_at" +
                    ") VALUES (?, ?, ?, ?, 'booking-attachments', ?, ?, ?, ?, NOW())",
                    bookingId,
                    driverId,
                    recipientName,
                    handoverRef,
                    photoPath,
                    signaturePath,
                    isCod && Boolean.TRUE.equals(request.cashCollectedConfirmed()),
                    collectCashInr
            );
        } catch (BadSqlGrammarException ex) {
            throw rethrowIfMissingMigration14("delivery_proofs", "42P01", ex);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "POD_ALREADY_SUBMITTED",
                    "Proof of Delivery has already been submitted for this booking."
            );
        }

        // 9. Complete booking and DROP stop
        jdbc.update(
                "UPDATE public.bookings " +
                "SET status = 'COMPLETED'::public.booking_status, final_amount_inr = ?, completed_at = NOW() " +
                "WHERE id = ?",
                finalFareInr,
                bookingId
        );
        jdbc.update(
                "UPDATE public.booking_stops SET completed_at = COALESCE(completed_at, NOW()) " +
                "WHERE booking_id = ? AND stop_type = 'DROP'::public.booking_stop_type",
                bookingId
        );

        // 10. Insert booking history and tracking event
        jdbc.update(
                "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                "VALUES (?, ?::public.booking_status, 'COMPLETED'::public.booking_status, ?, ?)",
                bookingId,
                booking.status(),
                authenticatedUserId,
                "Proof of Delivery confirmed"
        );
        String eventDesc = "Delivered (" + handoverRef + ")";
        if (eventDesc.length() > 300) {
            eventDesc = eventDesc.substring(0, 300);
        }
        jdbc.update(
                "INSERT INTO public.trip_tracking_events (" +
                "booking_id, driver_id, event_type, description, latitude, longitude" +
                ") VALUES (?, ?, 'COMPLETED', ?, NULL, NULL)",
                bookingId,
                driverId,
                eventDesc
        );

        // 11. Complete driver assignment
        jdbc.update(
                "UPDATE public.driver_assignments SET assignment_status = 'COMPLETED' " +
                "WHERE booking_id = ? AND driver_id = ? AND assignment_status = 'ACCEPTED'",
                bookingId,
                driverId
        );

        // 12 & 13. Insert driver earnings records and update COD cash due / blocking
        if (isCod) {
            if (commissionInr.compareTo(BigDecimal.ZERO) > 0) {
                jdbc.update(
                        "INSERT INTO public.driver_earnings (driver_id, booking_id, entry_type, amount_inr, currency, description) " +
                        "VALUES (?, ?, 'PLATFORM_COMMISSION'::public.earning_entry_type, ?, 'INR', ?)",
                        driverId,
                        bookingId,
                        commissionInr.negate(),
                        "COD commission owed (cash collected INR " + collectCashInr + ") — " + header.bookingNumber()
                );
            }
            BigDecimal nextDue = driver.cashDueInr().add(commissionInr).setScale(2, RoundingMode.HALF_UP);
            boolean shouldBlock = nextDue.compareTo(driver.cashDueLimitInr()) >= 0;
            try {
                jdbc.update(
                        "UPDATE public.driver_profiles " +
                        "SET completed_trips_count = completed_trips_count + 1, " +
                        "cash_due_inr = ?, cash_jobs_blocked = ? " +
                        "WHERE id = ?",
                        nextDue,
                        shouldBlock,
                        driverId
                );
            } catch (BadSqlGrammarException ex) {
                throw rethrowIfMissingMigration14("cash_due_inr", "42703", ex);
            }
            com.logistics.platform.events.OperationalEventService.emit(
                    jdbc,
                    com.logistics.platform.events.OperationalEventRequest.info(
                            "cod:collected:" + bookingId,
                            "COD_COLLECTED",
                            com.logistics.platform.events.AdminEventCategory.COD,
                            authenticatedUserId,
                            "DRIVER",
                            bookingId,
                            "COD",
                            driverId,
                            "COD Collected — " + header.bookingNumber(),
                            "Driver collected INR " + collectCashInr + " cash. Outstanding COD commission due: INR " + nextDue + ".",
                            "/super-admin/payouts",
                            java.util.Map.of("bookingNumber", header.bookingNumber(), "cashCollectedInr", collectCashInr.toPlainString(), "cashDueInr", nextDue.toPlainString())
                    )
            );
            if (shouldBlock) {
                com.logistics.platform.events.OperationalEventService.emit(
                        jdbc,
                        new com.logistics.platform.events.OperationalEventRequest(
                                "cod:blocked:" + driverId + ":" + bookingId,
                                "DRIVER_COD_BLOCKED",
                                com.logistics.platform.events.AdminEventCategory.SYSTEM_ALERTS,
                                "CRITICAL",
                                authenticatedUserId,
                                "SYSTEM",
                                bookingId,
                                "DRIVER",
                                driverId,
                                "Driver COD Jobs Blocked — Due Limit Reached",
                                "Driver " + driverId + " reached COD commission due limit (INR " + nextDue + " / " + driver.cashDueLimitInr() + ").",
                                "/super-admin/payouts",
                                java.util.Map.of("driverId", driverId.toString(), "cashDueInr", nextDue.toPlainString())
                        )
                );
            }
        } else {
            if (finalFareInr.compareTo(BigDecimal.ZERO) > 0) {
                jdbc.update(
                        "INSERT INTO public.driver_earnings (driver_id, booking_id, entry_type, amount_inr, currency, description) " +
                        "VALUES (?, ?, 'TRIP_PAYOUT'::public.earning_entry_type, ?, 'INR', ?)",
                        driverId,
                        bookingId,
                        finalFareInr,
                        "Trip fare credit — " + header.bookingNumber()
                );
            }
            if (commissionInr.compareTo(BigDecimal.ZERO) > 0) {
                jdbc.update(
                        "INSERT INTO public.driver_earnings (driver_id, booking_id, entry_type, amount_inr, currency, description) " +
                        "VALUES (?, ?, 'PLATFORM_COMMISSION'::public.earning_entry_type, ?, 'INR', ?)",
                        driverId,
                        bookingId,
                        commissionInr.negate(),
                        "Platform commission — " + header.bookingNumber()
                );
            }
            jdbc.update(
                    "UPDATE public.driver_profiles SET completed_trips_count = completed_trips_count + 1 WHERE id = ?",
                    driverId
            );
        }

        // 14. Safely release driver and vehicle if no other active booking references them
        releaseDriverAndVehicleIfIdle(driverId, booking.vehicleId(), bookingId);
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "pod:completed:" + bookingId,
                        "DELIVERY_COMPLETED_POD",
                        com.logistics.platform.events.AdminEventCategory.BOOKINGS,
                        authenticatedUserId,
                        "DRIVER",
                        bookingId,
                        "BOOKING",
                        bookingId,
                        "Delivery Completed (POD) — " + header.bookingNumber(),
                        "Proof of Delivery submitted for " + header.bookingNumber() + " (recipient: " + recipientName + ", final fare: INR " + finalFareInr + ").",
                        "/super-admin/bookings",
                        java.util.Map.of("bookingNumber", header.bookingNumber(), "handoverReference", handoverRef, "cod", isCod)
                )
        );

        return loadHistoryItemById(bookingId, driverId);
    }

    private void releaseDriverAndVehicleIfIdle(UUID driverId, UUID vehicleId, UUID currentBookingId) {
        List<UUID> otherDriverBookings = jdbc.query(
                "SELECT id FROM public.bookings WHERE driver_id = ? AND id <> ? AND status IN (" +
                "'DRIVER_ASSIGNED'::public.booking_status, 'DRIVER_ARRIVED_PICKUP'::public.booking_status, " +
                "'LOADING'::public.booking_status, 'IN_TRANSIT'::public.booking_status, 'ARRIVED_DROP'::public.booking_status)",
                (rs, i) -> rs.getObject("id", UUID.class),
                driverId,
                currentBookingId
        );
        if (otherDriverBookings.isEmpty()) {
            jdbc.update(
                    "UPDATE public.driver_profiles SET availability_status = 'ONLINE'::public.driver_availability WHERE id = ?",
                    driverId
            );
        }

        if (vehicleId != null) {
            List<UUID> otherVehicleBookings = jdbc.query(
                    "SELECT id FROM public.bookings WHERE vehicle_id = ? AND id <> ? AND status IN (" +
                    "'DRIVER_ASSIGNED'::public.booking_status, 'DRIVER_ARRIVED_PICKUP'::public.booking_status, " +
                    "'LOADING'::public.booking_status, 'IN_TRANSIT'::public.booking_status, 'ARRIVED_DROP'::public.booking_status)",
                    (rs, i) -> rs.getObject("id", UUID.class),
                    vehicleId,
                    currentBookingId
            );
            if (otherVehicleBookings.isEmpty()) {
                jdbc.update("UPDATE public.vehicles SET is_available = TRUE WHERE id = ?", vehicleId);
            }
        }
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

    private BookingPodLockRow lockBooking(UUID bookingId) {
        List<BookingPodLockRow> rows = jdbc.query(
                "SELECT id, driver_id, vehicle_id, status::TEXT AS status " +
                "FROM public.bookings WHERE id = ? FOR UPDATE",
                (rs, i) -> new BookingPodLockRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getObject("vehicle_id", UUID.class),
                        rs.getString("status")
                ),
                bookingId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Trip not found: " + bookingId);
        }
        return rows.getFirst();
    }

    private DriverCodLockRow lockDriverProfileForPod(UUID driverId) {
        List<DriverCodLockRow> rows;
        try {
            rows = jdbc.query(
                    "SELECT id, cash_due_inr, cash_due_limit_inr FROM public.driver_profiles WHERE id = ? FOR UPDATE",
                    (rs, i) -> new DriverCodLockRow(
                            rs.getObject("id", UUID.class),
                            rs.getBigDecimal("cash_due_inr"),
                            rs.getBigDecimal("cash_due_limit_inr")
                    ),
                    driverId
            );
        } catch (BadSqlGrammarException ex) {
            throw rethrowIfMissingMigration14("cash_due_inr", "42703", ex);
        }
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Driver profile not found: " + driverId);
        }
        DriverCodLockRow row = rows.getFirst();
        return new DriverCodLockRow(
                row.driverId(),
                row.cashDueInr() != null ? row.cashDueInr() : BigDecimal.ZERO,
                row.cashDueLimitInr() != null ? row.cashDueLimitInr() : new BigDecimal("1500.00")
        );
    }

    private void lockVehicle(UUID vehicleId) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.vehicles WHERE id = ? FOR UPDATE",
                (rs, i) -> rs.getObject("id", UUID.class),
                vehicleId
        );
        if (ids.isEmpty()) {
            throw new ResourceNotFoundException("Vehicle not found: " + vehicleId);
        }
    }

    private TripHeaderRow loadTripHeaderByIdForDriver(UUID bookingId, UUID driverId) {
        List<TripHeaderRow> rows = jdbc.query(
                "SELECT b.id AS booking_id, " +
                "b.booking_number, " +
                "b.status::TEXT AS booking_status, " +
                "COALESCE(b.final_amount_inr, b.quoted_amount_inr, 0.00) AS estimated_fare_inr, " +
                "COALESCE(pr.platform_commission_pct, 15.00) AS platform_commission_pct, " +
                "pay.payment_method, " +
                "pay.amount_inr AS payment_amount_inr " +
                "FROM public.bookings b " +
                "LEFT JOIN public.fare_breakdowns fb ON fb.booking_id = b.id " +
                "LEFT JOIN public.pricing_rules pr ON pr.id = fb.pricing_rule_id " +
                "LEFT JOIN LATERAL (" +
                "    SELECT p.payment_method::TEXT AS payment_method, p.amount_inr " +
                "    FROM public.payments p " +
                "    WHERE p.booking_id = b.id " +
                "    ORDER BY p.created_at DESC LIMIT 1" +
                ") pay ON TRUE " +
                "WHERE b.id = ? AND b.driver_id = ?",
                (rs, i) -> new TripHeaderRow(
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("booking_number"),
                        rs.getString("booking_status"),
                        rs.getBigDecimal("estimated_fare_inr"),
                        rs.getBigDecimal("platform_commission_pct"),
                        rs.getString("payment_method"),
                        rs.getBigDecimal("payment_amount_inr")
                ),
                bookingId,
                driverId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Trip not found for driver: " + bookingId);
        }
        return rows.getFirst();
    }

    private DriverTripHistoryItemDto loadHistoryItemById(UUID bookingId, UUID driverId) {
        List<HistoryRow> rows;
        try {
            rows = jdbc.query(
                    "SELECT b.id AS booking_id, " +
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
                    "WHERE b.id = ? AND b.driver_id = ?",
                    (rs, i) -> new HistoryRow(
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
                    ),
                    bookingId,
                    driverId
            );
        } catch (BadSqlGrammarException ex) {
            throw rethrowIfMissingMigration14("delivery_proofs", "42P01", ex);
        }
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Completed trip not found: " + bookingId);
        }
        return toHistoryItemDto(rows.getFirst());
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

        BigDecimal finalFare = row.finalFareInr();
        BigDecimal payout = computeDriverPayout(finalFare, row.platformCommissionPct());
        String paymentMethod = row.paymentMethod() != null ? row.paymentMethod() : "RAZORPAY_UPI";
        BigDecimal collectCash = resolveCollectCashInr(paymentMethod, row.paymentAmountInr(), finalFare);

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
                        rs.getDouble("latitude"),
                        rs.getDouble("longitude"),
                        toInstant(rs.getTimestamp("arrived_at")),
                        toInstant(rs.getTimestamp("completed_at"))
                ),
                bookingId
        );
    }

    private static ApiException rethrowIfMissingMigration14(
            String objectName,
            String expectedSqlState,
            BadSqlGrammarException cause
    ) {
        SQLException sqlException = cause.getSQLException();
        String sqlState = sqlException != null ? sqlException.getSQLState() : null;
        String detail = sqlException != null && sqlException.getMessage() != null
                ? sqlException.getMessage()
                : cause.getMessage();
        if (expectedSqlState.equals(sqlState)
                && detail != null
                && detail.toLowerCase(Locale.ROOT).contains(objectName.toLowerCase(Locale.ROOT))) {
            log.warn("Missing Migration 14 schema object '{}' (SQLState {}) detected during POD operation.",
                    objectName, expectedSqlState, cause);
            return new ApiException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "SCHEMA_MIGRATION_REQUIRED",
                    "Required database schema object is missing (" + objectName + "). Apply canonical Migration 14 before enabling POD operations."
            );
        }
        throw cause;
    }

    private static String resolvePodPhotoPath(UUID userId, UUID bookingId, SubmitPodRequest request) {
        String storagePath = trimToNull(request.photoStoragePath());
        if (storagePath != null) {
            return storagePath;
        }
        String photoName = trimToNull(request.photoName());
        if (photoName == null) {
            return null;
        }
        String safeName = photoName.replaceAll("[^a-zA-Z0-9._-]", "_");
        return userId + "/pod-" + bookingId + "-" + safeName;
    }

    private static String resolvePodSignaturePath(UUID userId, UUID bookingId, SubmitPodRequest request) {
        String storagePath = trimToNull(request.signatureStoragePath());
        if (storagePath != null) {
            return storagePath;
        }
        if (trimToNull(request.signatureDataUrl()) != null) {
            return userId + "/pod-" + bookingId + "-signature.png";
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

    private static void validateOwnedStoragePathIfPresent(UUID userId, String storagePath) {
        if (storagePath == null || storagePath.isBlank()) {
            return;
        }
        String expectedPrefix = userId + "/";
        if (storagePath.contains("..") || !storagePath.startsWith(expectedPrefix)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "STORAGE_PATH_FORBIDDEN",
                    "POD storage path must belong to the authenticated driver."
            );
        }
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

    private record BookingPodLockRow(
            UUID id,
            UUID driverId,
            UUID vehicleId,
            String status
    ) {
    }

    private record DriverCodLockRow(
            UUID driverId,
            BigDecimal cashDueInr,
            BigDecimal cashDueLimitInr
    ) {
    }

    private record TripHeaderRow(
            UUID bookingId,
            String bookingNumber,
            String bookingStatus,
            BigDecimal estimatedFareInr,
            BigDecimal platformCommissionPct,
            String paymentMethod,
            BigDecimal paymentAmountInr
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
