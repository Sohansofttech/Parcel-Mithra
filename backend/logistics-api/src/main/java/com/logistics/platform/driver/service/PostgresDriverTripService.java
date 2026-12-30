package com.logistics.platform.driver.service;

import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.delivery.service.DeliveryCompletionOtpService;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.notification.service.CustomerNotificationService;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverDocumentSpec;
import com.logistics.platform.driver.dto.DriverOfferStopDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto.PodSummaryDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import com.logistics.platform.driver.dto.TripTransitionRequest;
import com.logistics.platform.driver.service.StorageSignedUrlService.SignedUploadUrl;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * PostgreSQL-backed active trip workflow, Pickup OTP verification, Proof of Delivery
 * ledger settlement, and driver trip history service.
 */
public class PostgresDriverTripService implements DriverTripService {

    private static final String TWO_WHEELER_CATEGORY = "TWO_WHEELER";
    private static final String POD_BUCKET = "booking-attachments";
    private static final String PICKUP_OTP_FAILED_EVENT = "PICKUP_OTP_FAILED";
    public static final int MAX_PICKUP_OTP_ATTEMPTS = 5;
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
    private static final Set<String> POD_ALLOWED_BOOKING_STATUSES = Set.of(
            BookingStatus.IN_TRANSIT.name(),
            BookingStatus.ARRIVED_DROP.name()
    );

    private final JdbcTemplate jdbc;
    private final StorageSignedUrlService storageSignedUrlService;
    private final DeliveryCompletionOtpService deliveryOtpService;

    public PostgresDriverTripService(DataSource dataSource) {
        this(new JdbcTemplate(dataSource), null, null);
    }

    public PostgresDriverTripService(DataSource dataSource, StorageSignedUrlService storageSignedUrlService) {
        this(new JdbcTemplate(dataSource), storageSignedUrlService, null);
    }

    public PostgresDriverTripService(
            DataSource dataSource,
            StorageSignedUrlService storageSignedUrlService,
            DeliveryCompletionOtpService deliveryOtpService
    ) {
        this(new JdbcTemplate(dataSource), storageSignedUrlService, deliveryOtpService);
    }

    public PostgresDriverTripService(JdbcTemplate jdbc) {
        this(jdbc, null, null);
    }

    public PostgresDriverTripService(JdbcTemplate jdbc, StorageSignedUrlService storageSignedUrlService) {
        this(jdbc, storageSignedUrlService, null);
    }

    public PostgresDriverTripService(
            JdbcTemplate jdbc,
            StorageSignedUrlService storageSignedUrlService,
            DeliveryCompletionOtpService deliveryOtpService
    ) {
        this.jdbc = jdbc;
        this.storageSignedUrlService = storageSignedUrlService;
        this.deliveryOtpService = deliveryOtpService;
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
    @Transactional(noRollbackFor = ApiException.class)
    public DriverActiveTripDto transitionTrip(UUID authenticatedUserId, UUID tripId, TripTransitionRequest request) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        BookingTransitionLockRow booking = lockBooking(tripId);

        if (booking.driverId() == null || !driverId.equals(booking.driverId())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "TRIP_OWNERSHIP_FORBIDDEN",
                    "You do not have permission to update this trip."
            );
        }

        String currentEffectiveStatus = resolveEffectiveStatus(booking.id(), booking.status());
        TripStateMachine.validateTransition(currentEffectiveStatus, request.nextStatus());
        String targetStatus = TripStateMachine.normalizeTargetStatus(request.nextStatus());

        if (BookingStatus.LOADING.name().equals(targetStatus)) {
            Long failedAttemptsObj = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM public.trip_tracking_events WHERE booking_id = ? AND event_type = ?",
                    Long.class,
                    tripId,
                    PICKUP_OTP_FAILED_EVENT
            );
            long failedAttempts = failedAttemptsObj != null ? failedAttemptsObj : 0L;
            if (failedAttempts >= MAX_PICKUP_OTP_ATTEMPTS) {
                throw new ApiException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "PICKUP_OTP_ATTEMPTS_EXCEEDED",
                        "Maximum pickup code attempts (" + MAX_PICKUP_OTP_ATTEMPTS + ") exceeded. Contact customer support."
                );
            }

            String cleanOtp = trimToNull(request.pickupCode());
            if (cleanOtp == null || !cleanOtp.matches("^\\d{4,6}$")) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_PICKUP_OTP",
                        "Enter the 4 to 6 digit Pickup Code from the sender."
                );
            }
            if (booking.pickupOtpHash() == null || !sha256Hex(cleanOtp).equals(booking.pickupOtpHash())) {
                long nextFailures = failedAttempts + 1L;
                insertTrackingEvent(
                        tripId,
                        driverId,
                        PICKUP_OTP_FAILED_EVENT,
                        "Failed pickup code attempt " + nextFailures + " of " + MAX_PICKUP_OTP_ATTEMPTS,
                        request.latitude(),
                        request.longitude()
                );
                if (nextFailures >= MAX_PICKUP_OTP_ATTEMPTS) {
                    throw new ApiException(
                            HttpStatus.TOO_MANY_REQUESTS,
                            "PICKUP_OTP_ATTEMPTS_EXCEEDED",
                            "Incorrect Pickup Code. Maximum attempts (" + MAX_PICKUP_OTP_ATTEMPTS + ") reached; pickup verification is now locked."
                    );
                }
                long remaining = MAX_PICKUP_OTP_ATTEMPTS - nextFailures;
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_PICKUP_OTP",
                        "Pickup Code does not match sender verification OTP. " + remaining + " attempt(s) remaining."
                );
            }
            jdbc.update(
                    "UPDATE public.bookings " +
                            "SET status = 'LOADING'::public.booking_status, pickup_otp_verified_at = NOW(), " +
                            "started_at = COALESCE(started_at, NOW()) WHERE id = ?",
                    tripId
            );
            jdbc.update(
                    "UPDATE public.booking_stops SET completed_at = COALESCE(completed_at, NOW()) " +
                            "WHERE booking_id = ? AND stop_type = 'PICKUP'::public.booking_stop_type",
                    tripId
            );
            insertStatusHistory(tripId, booking.status(), targetStatus, authenticatedUserId, "Pickup OTP verified and parcel loaded");
            insertTrackingEvent(tripId, driverId, targetStatus, "Parcel picked up and verified", request.latitude(), request.longitude());
        } else if (TripStateMachine.HEADING_TO_PICKUP.equals(targetStatus)) {
            insertTrackingEvent(tripId, driverId, TripStateMachine.HEADING_TO_PICKUP, "Driver heading to pickup", request.latitude(), request.longitude());
        } else if (BookingStatus.CANCELLED_BY_DRIVER.name().equals(targetStatus)) {
            String cleanReason = trimToNull(request.reason());
            String effectiveReason = cleanReason != null ? cleanReason : "Cancelled by driver";
            jdbc.update(
                    "UPDATE public.bookings " +
                            "SET status = 'CANCELLED_BY_DRIVER'::public.booking_status, cancelled_at = NOW(), cancellation_reason = ? " +
                            "WHERE id = ?",
                    effectiveReason,
                    tripId
            );
            insertStatusHistory(tripId, booking.status(), targetStatus, authenticatedUserId, effectiveReason);
            insertTrackingEvent(tripId, driverId, targetStatus, effectiveReason, request.latitude(), request.longitude());
            jdbc.update(
                    "UPDATE public.driver_assignments SET assignment_status = 'UNASSIGNED', notes = ? " +
                            "WHERE booking_id = ? AND driver_id = ? AND assignment_status = 'ACCEPTED'",
                    effectiveReason,
                    tripId,
                    driverId
            );
            jdbc.update(
                    "UPDATE public.driver_profiles SET availability_status = 'ONLINE'::public.driver_availability WHERE id = ?",
                    driverId
            );
        } else {
            jdbc.update(
                    "UPDATE public.bookings SET status = ?::public.booking_status WHERE id = ?",
                    targetStatus,
                    tripId
            );
            if (BookingStatus.DRIVER_ARRIVED_PICKUP.name().equals(targetStatus)) {
                jdbc.update(
                        "UPDATE public.booking_stops SET arrived_at = COALESCE(arrived_at, NOW()) " +
                                "WHERE booking_id = ? AND stop_type = 'PICKUP'::public.booking_stop_type",
                        tripId
                );
            } else if (BookingStatus.ARRIVED_DROP.name().equals(targetStatus)) {
                jdbc.update(
                        "UPDATE public.booking_stops SET arrived_at = COALESCE(arrived_at, NOW()) " +
                                "WHERE booking_id = ? AND stop_type = 'DROP'::public.booking_stop_type",
                        tripId
                );
            }
            insertStatusHistory(tripId, booking.status(), targetStatus, authenticatedUserId, "Driver updated trip stage");
            insertTrackingEvent(tripId, driverId, targetStatus, "Trip transitioned to " + targetStatus, request.latitude(), request.longitude());
        }

        notifyCustomerForTripStage(tripId, targetStatus, trimToNull(request.reason()));

        return loadTripByIdForDriver(tripId, driverId);
    }

    private void notifyCustomerForTripStage(UUID bookingId, String targetStatus, String reason) {
        List<UUID> customerUserIds = jdbc.query(
                "SELECT cp.user_id FROM public.bookings b " +
                        "JOIN public.customer_profiles cp ON cp.id = b.customer_id WHERE b.id = ?",
                (rs, i) -> rs.getObject(1, UUID.class),
                bookingId
        );
        if (customerUserIds.isEmpty() || customerUserIds.getFirst() == null) {
            return;
        }
        UUID customerUserId = customerUserIds.getFirst();
        switch (targetStatus) {
            case TripStateMachine.HEADING_TO_PICKUP -> CustomerNotificationService.insertInApp(
                    jdbc, customerUserId, bookingId, "BOOKING",
                    "Partner Approaching Pickup",
                    "Your delivery partner is heading to the pickup location."
            );
            case "DRIVER_ARRIVED_PICKUP" -> CustomerNotificationService.insertInApp(
                    jdbc, customerUserId, bookingId, "BOOKING",
                    "Partner Arrived at Pickup",
                    "Your delivery partner has arrived at the pickup location. Share the Pickup OTP."
            );
            case "LOADING" -> CustomerNotificationService.insertInApp(
                    jdbc, customerUserId, bookingId, "BOOKING",
                    "Pickup Completed",
                    "Your parcel has been picked up and verified by the delivery partner."
            );
            case "IN_TRANSIT" -> CustomerNotificationService.insertInApp(
                    jdbc, customerUserId, bookingId, "BOOKING",
                    "Delivery Started",
                    "Your parcel is now in transit. Track live progress in the Live Tracking screen."
            );
            case "ARRIVED_DROP" -> CustomerNotificationService.insertInApp(
                    jdbc, customerUserId, bookingId, "BOOKING",
                    "Partner Arrived at Drop-off",
                    "Your delivery partner has reached the delivery location. Share your drop-off OTP if requested."
            );
            case "CANCELLED_BY_DRIVER" -> {
                String msg = reason != null ? " Reason: " + reason : "";
                CustomerNotificationService.insertInApp(
                        jdbc, customerUserId, bookingId, "BOOKING",
                        "Delivery Cancelled by Partner",
                        "Your assigned partner cancelled this trip." + msg
                );
                CustomerNotificationService.notifySuperAdmins(
                        jdbc, bookingId, "BOOKING",
                        "Agent Cancelled Active Trip",
                        "Booking " + bookingId + " was cancelled by the driver." + msg
                );
            }
            default -> {
                // No customer alert needed for internal transitions
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentUploadUrlResponse createPodUploadUrl(
            UUID authenticatedUserId,
            UUID tripId,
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
        TripHeaderRow header = loadTripHeaderByIdForDriver(tripId, driverId);
        if (!POD_ALLOWED_BOOKING_STATUSES.contains(header.bookingStatus())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "INVALID_TRIP_TRANSITION",
                    "POD upload is allowed only when trip is IN_TRANSIT or ARRIVED_DROP (current: " + header.bookingStatus() + ")."
            );
        }

        String ext = DriverDocumentSpec.extensionForMimeType(mimeType);
        String storagePath = authenticatedUserId + "/pod-" + tripId + "-"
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
            UUID tripId,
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

        DriverCodLockRow driver = lockDriverProfileForPod(authenticatedUserId);
        BookingTransitionLockRow booking = lockBooking(tripId);

        if (booking.driverId() == null || !driver.driverId().equals(booking.driverId())) {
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

        if (deliveryOtpService != null && deliveryOtpService.requiresDeliveryOtpVerification(tripId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "DELIVERY_OTP_REQUIRED",
                    "Verify the customer's 6-digit Delivery Completion OTP before completing delivery."
            );
        }

        TripHeaderRow header = loadTripHeaderByIdForDriver(tripId, driver.driverId());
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
        String photoPath = resolvePodPhotoPath(authenticatedUserId, tripId, request);
        String signaturePath = resolvePodSignaturePath(authenticatedUserId, tripId, request);
        validateOwnedStoragePathIfPresent(authenticatedUserId, photoPath);
        validateOwnedStoragePathIfPresent(authenticatedUserId, signaturePath);

        jdbc.update(
                "INSERT INTO public.delivery_proofs (" +
                        "booking_id, driver_id, recipient_name, handover_reference, " +
                        "photo_storage_bucket, photo_storage_path, signature_storage_path, " +
                        "cash_collected_confirmed, cash_collected_inr, delivered_at" +
                        ") VALUES (?, ?, ?, ?, 'booking-attachments', ?, ?, ?, ?, NOW())",
                tripId,
                driver.driverId(),
                recipientName,
                handoverRef,
                photoPath,
                signaturePath,
                Boolean.TRUE.equals(request.cashCollectedConfirmed()),
                collectCashInr
        );

        jdbc.update(
                "UPDATE public.bookings " +
                        "SET status = 'COMPLETED'::public.booking_status, final_amount_inr = ?, completed_at = NOW() " +
                        "WHERE id = ?",
                finalFareInr,
                tripId
        );
        jdbc.update(
                "UPDATE public.booking_stops SET completed_at = COALESCE(completed_at, NOW()) " +
                        "WHERE booking_id = ? AND stop_type = 'DROP'::public.booking_stop_type",
                tripId
        );
        insertStatusHistory(tripId, booking.status(), BookingStatus.COMPLETED.name(), authenticatedUserId, "Proof of Delivery confirmed");
        insertTrackingEvent(tripId, driver.driverId(), BookingStatus.COMPLETED.name(), "Delivered (" + handoverRef + ")", null, null);

        jdbc.update(
                "UPDATE public.driver_assignments SET assignment_status = 'COMPLETED' " +
                        "WHERE booking_id = ? AND driver_id = ? AND assignment_status = 'ACCEPTED'",
                tripId,
                driver.driverId()
        );

        if (isCod) {
            if (commissionInr.compareTo(BigDecimal.ZERO) > 0) {
                jdbc.update(
                        "INSERT INTO public.driver_earnings (driver_id, booking_id, entry_type, amount_inr, currency, description) " +
                                "VALUES (?, ?, 'PLATFORM_COMMISSION'::public.earning_entry_type, ?, 'INR', ?)",
                        driver.driverId(),
                        tripId,
                        commissionInr.negate(),
                        "COD commission owed (cash collected INR " + collectCashInr + ") — " + header.bookingNumber()
                );
            }
            BigDecimal nextDue = driver.cashDueInr().add(commissionInr).setScale(2, RoundingMode.HALF_UP);
            boolean shouldBlock = nextDue.compareTo(driver.cashDueLimitInr()) >= 0;
            jdbc.update(
                    "UPDATE public.driver_profiles " +
                            "SET completed_trips_count = completed_trips_count + 1, " +
                            "availability_status = 'ONLINE'::public.driver_availability, " +
                            "cash_due_inr = ?, cash_jobs_blocked = ? " +
                            "WHERE id = ?",
                    nextDue,
                    shouldBlock,
                    driver.driverId()
            );
        } else {
            if (finalFareInr.compareTo(BigDecimal.ZERO) > 0) {
                jdbc.update(
                        "INSERT INTO public.driver_earnings (driver_id, booking_id, entry_type, amount_inr, currency, description) " +
                                "VALUES (?, ?, 'TRIP_PAYOUT'::public.earning_entry_type, ?, 'INR', ?)",
                        driver.driverId(),
                        tripId,
                        finalFareInr,
                        "Trip fare credit — " + header.bookingNumber()
                );
            }
            if (commissionInr.compareTo(BigDecimal.ZERO) > 0) {
                jdbc.update(
                        "INSERT INTO public.driver_earnings (driver_id, booking_id, entry_type, amount_inr, currency, description) " +
                                "VALUES (?, ?, 'PLATFORM_COMMISSION'::public.earning_entry_type, ?, 'INR', ?)",
                        driver.driverId(),
                        tripId,
                        commissionInr.negate(),
                        "Platform commission — " + header.bookingNumber()
                );
            }
            jdbc.update(
                    "UPDATE public.driver_profiles " +
                            "SET completed_trips_count = completed_trips_count + 1, " +
                            "availability_status = 'ONLINE'::public.driver_availability " +
                            "WHERE id = ?",
                    driver.driverId()
            );
        }

        List<UUID> customerUserIds = jdbc.query(
                "SELECT cp.user_id FROM public.bookings b " +
                        "JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                        "WHERE b.id = ?",
                (rs, i) -> rs.getObject(1, UUID.class),
                tripId
        );
        if (!customerUserIds.isEmpty() && customerUserIds.getFirst() != null) {
            jdbc.update(
                    "INSERT INTO public.notifications (recipient_id, booking_id, channel, category, title, body) " +
                            "VALUES (?, ?, 'IN_APP', 'BOOKING', ?, ?)",
                    customerUserIds.getFirst(),
                    tripId,
                    "Delivery Completed — " + header.bookingNumber(),
                    "Your booking " + header.bookingNumber() + " has been delivered (Ref: " + handoverRef + ")."
            );
        }
        CustomerNotificationService.notifySuperAdmins(
                jdbc, tripId, "BOOKING",
                "Delivery Completed — " + header.bookingNumber(),
                "Booking " + header.bookingNumber() + " has been marked COMPLETED (Ref: " + handoverRef + ")."
        );

        return loadHistoryItemById(tripId, driver.driverId());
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

    private DriverTripHistoryItemDto loadHistoryItemById(UUID tripId, UUID driverId) {
        List<HistoryRow> rows = jdbc.query(
                historySelectSql("WHERE b.id = ? AND b.driver_id = ?"),
                this::mapHistoryRow,
                tripId,
                driverId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Completed trip not found: " + tripId);
        }
        return toHistoryItemDto(rows.getFirst());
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

    private BookingTransitionLockRow lockBooking(UUID bookingId) {
        List<BookingTransitionLockRow> rows = jdbc.query(
                "SELECT id, driver_id, status::TEXT AS status, pickup_otp_hash, started_at " +
                        "FROM public.bookings WHERE id = ? FOR UPDATE",
                (rs, i) -> new BookingTransitionLockRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getString("status"),
                        rs.getString("pickup_otp_hash"),
                        toInstant(rs.getTimestamp("started_at"))
                ),
                bookingId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Trip not found: " + bookingId);
        }
        return rows.getFirst();
    }

    private DriverCodLockRow lockDriverProfileForPod(UUID userId) {
        List<DriverCodLockRow> rows = jdbc.query(
                "SELECT id, cash_due_inr, cash_due_limit_inr FROM public.driver_profiles WHERE user_id = ? FOR UPDATE",
                (rs, i) -> new DriverCodLockRow(
                        rs.getObject("id", UUID.class),
                        rs.getBigDecimal("cash_due_inr"),
                        rs.getBigDecimal("cash_due_limit_inr")
                ),
                userId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Driver profile not found for authenticated user.");
        }
        DriverCodLockRow row = rows.getFirst();
        return new DriverCodLockRow(
                row.driverId(),
                row.cashDueInr() != null ? row.cashDueInr() : BigDecimal.ZERO,
                row.cashDueLimitInr() != null ? row.cashDueLimitInr() : new BigDecimal("1500.00")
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

    private void insertStatusHistory(UUID bookingId, String fromStatus, String toStatus, UUID changedBy, String reason) {
        jdbc.update(
                "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                        "VALUES (?, ?::public.booking_status, ?::public.booking_status, ?, ?)",
                bookingId,
                fromStatus,
                toStatus,
                changedBy,
                reason
        );
    }

    private void insertTrackingEvent(
            UUID bookingId,
            UUID driverId,
            String eventType,
            String description,
            Double latitude,
            Double longitude
    ) {
        jdbc.update(
                "INSERT INTO public.trip_tracking_events (booking_id, driver_id, event_type, description, latitude, longitude) " +
                        "VALUES (?, ?, ?, ?, ?, ?)",
                bookingId,
                driverId,
                eventType,
                description,
                latitude,
                longitude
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

    private static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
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

    private record BookingTransitionLockRow(
            UUID id,
            UUID driverId,
            String status,
            String pickupOtpHash,
            Instant startedAt
    ) {
    }

    private record DriverCodLockRow(
            UUID driverId,
            BigDecimal cashDueInr,
            BigDecimal cashDueLimitInr
    ) {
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
