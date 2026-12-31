package com.logistics.platform.delivery.service;

import com.logistics.platform.auth.util.CryptoUtils;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.config.AppIntegrationProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import java.util.Set;
import java.util.UUID;

/**
 * Drop-off Delivery Completion OTP service backed by {@code public.delivery_completion_otps}.
 * Completely separate from Login OTP ({@code auth_otp_challenges}) and Pickup OTP
 * ({@code bookings.pickup_otp_hash}).
 *
 * <p>Stores ONLY a salted HMAC-SHA256 hash — never plaintext OTPs — and never logs OTP values.</p>
 */
@Service
public class DeliveryCompletionOtpService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryCompletionOtpService.class);
    private static final int OTP_LENGTH = 6;
    private static final int OTP_EXPIRY_MINUTES = 15;
    private static final int MAX_ATTEMPTS = 5;
    private static final Set<String> REQUESTABLE_STATUSES = Set.of(
            "DRIVER_ASSIGNED", "DRIVER_ARRIVED_PICKUP", "LOADING", "IN_TRANSIT", "ARRIVED_DROP"
    );
    private static final Set<String> VERIFIABLE_STATUSES = Set.of("IN_TRANSIT", "ARRIVED_DROP");

    private final JdbcTemplate jdbc;
    private final AppIntegrationProperties properties;

    @Autowired
    public DeliveryCompletionOtpService(
            ObjectProvider<DataSource> dataSourceProvider,
            AppIntegrationProperties properties
    ) {
        DataSource ds = dataSourceProvider.getIfAvailable();
        this.jdbc = ds != null ? new JdbcTemplate(ds) : null;
        this.properties = properties;
    }

    public DeliveryCompletionOtpService(JdbcTemplate jdbc, AppIntegrationProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    public record DeliveryOtpIssuedResponse(
            UUID bookingId,
            String bookingNumber,
            String otp,
            Instant expiresAt,
            int maxAttempts,
            String channel
    ) {
    }

    public record DeliveryOtpVerifyResult(
            UUID bookingId,
            boolean verified,
            Instant verifiedAt
    ) {
    }

    public record VerifyDeliveryOtpRequest(String otp) {
    }

    @Transactional
    public DeliveryOtpIssuedResponse generateForCustomer(UUID bookingId, UUID customerUserId) {
        requireDatabase();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT b.id, b.booking_number, b.driver_id, b.status::TEXT AS status, cp.user_id AS owner_user_id " +
                        "FROM public.bookings b " +
                        "JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                        "WHERE b.id = ? FOR UPDATE OF b",
                bookingId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        Map<String, Object> booking = rows.getFirst();
        if (!customerUserId.equals(booking.get("owner_user_id"))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "BOOKING_ACCESS_DENIED",
                    "You can only request a delivery OTP for your own booking.");
        }
        String status = String.valueOf(booking.get("status"));
        if (!REQUESTABLE_STATUSES.contains(status)) {
            throw new ApiException(HttpStatus.CONFLICT, "DELIVERY_OTP_NOT_ELIGIBLE",
                    "Delivery OTP is available only while a delivery is active (current status: " + status + ").");
        }
        UUID driverId = (UUID) booking.get("driver_id");
        if (driverId == null) {
            throw new ApiException(HttpStatus.CONFLICT, "AGENT_NOT_ASSIGNED",
                    "A delivery partner must be assigned before generating a drop-off OTP.");
        }

        // Invalidate any previous active delivery OTP so only the latest code is valid
        jdbc.update(
                "UPDATE public.delivery_completion_otps SET consumed_at = NOW() " +
                        "WHERE booking_id = ? AND consumed_at IS NULL AND verified_at IS NULL",
                bookingId
        );

        String otp = CryptoUtils.generateNumericOtp(OTP_LENGTH);
        String salt = CryptoUtils.generateSaltHex(16);
        String hash = CryptoUtils.hashOtp(otp, salt, properties.getAuth().getOtpHashPepper());
        Instant expiresAt = Instant.now().plusSeconds(OTP_EXPIRY_MINUTES * 60L);
        String bookingNumber = String.valueOf(booking.get("booking_number"));

        jdbc.update(
                "INSERT INTO public.delivery_completion_otps " +
                        "(booking_id, driver_id, otp_hash, otp_salt, expires_at, attempts_count, max_attempts, generated_by) " +
                        "VALUES (?, ?, ?, ?, ?, 0, ?, ?)",
                bookingId, driverId, hash, salt, Timestamp.from(expiresAt), MAX_ATTEMPTS, customerUserId
        );

        // Deliver via approved IN_APP notification channel (do not store plaintext OTP in DB notification body)
        jdbc.update(
                "INSERT INTO public.notifications (recipient_id, booking_id, channel, category, title, body) " +
                        "VALUES (?, ?, 'IN_APP', 'DELIVERY_OTP', ?, ?)",
                customerUserId,
                bookingId,
                "Delivery Completion OTP Ready — " + bookingNumber,
                "A new 6-digit drop-off OTP was generated for booking " + bookingNumber
                        + ". Share it only with your assigned delivery partner at handover (expires in "
                        + OTP_EXPIRY_MINUTES + " minutes)."
        );

        jdbc.update(
                "INSERT INTO public.trip_tracking_events (booking_id, driver_id, event_type, description) " +
                        "VALUES (?, ?, 'DELIVERY_OTP_GENERATED', 'Customer generated a new drop-off completion OTP')",
                bookingId, driverId
        );

        log.info("Generated drop-off delivery completion OTP for booking {}", bookingId);
        return new DeliveryOtpIssuedResponse(bookingId, bookingNumber, otp, expiresAt, MAX_ATTEMPTS, "IN_APP");
    }

    @Transactional(noRollbackFor = ApiException.class)
    public DeliveryOtpVerifyResult verifyForDriver(UUID bookingId, UUID driverUserId, String candidateOtp) {
        requireDatabase();
        String cleanOtp = candidateOtp != null ? candidateOtp.trim() : "";
        if (!cleanOtp.matches("^[0-9]{6}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DELIVERY_OTP_FORMAT",
                    "Enter the 6-digit Delivery Completion OTP shared by the customer.");
        }

        List<UUID> driverIds = jdbc.query(
                "SELECT id FROM public.driver_profiles WHERE user_id = ?",
                (rs, i) -> rs.getObject(1, UUID.class),
                driverUserId
        );
        if (driverIds.isEmpty()) {
            throw new ResourceNotFoundException("Driver profile not found for authenticated user.");
        }
        UUID driverId = driverIds.getFirst();

        List<Map<String, Object>> bookingRows = jdbc.queryForList(
                "SELECT id, booking_number, driver_id, status::TEXT AS status FROM public.bookings WHERE id = ? FOR UPDATE",
                bookingId
        );
        if (bookingRows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        Map<String, Object> booking = bookingRows.getFirst();
        if (!driverId.equals(booking.get("driver_id"))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TRIP_OWNERSHIP_FORBIDDEN",
                    "Only the assigned delivery partner can verify the delivery completion OTP.");
        }
        String status = String.valueOf(booking.get("status"));
        if (!VERIFIABLE_STATUSES.contains(status)) {
            throw new ApiException(HttpStatus.CONFLICT, "DELIVERY_OTP_INVALID_STAGE",
                    "Delivery OTP can be verified only when trip is IN_TRANSIT or ARRIVED_DROP (current: " + status + ").");
        }

        List<Map<String, Object>> otpRows = jdbc.queryForList(
                "SELECT id, otp_hash, otp_salt, expires_at, attempts_count, max_attempts, verified_at, consumed_at " +
                        "FROM public.delivery_completion_otps WHERE booking_id = ? " +
                        "ORDER BY created_at DESC LIMIT 1 FOR UPDATE",
                bookingId
        );
        if (otpRows.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DELIVERY_OTP_NOT_FOUND",
                    "No delivery completion OTP has been requested by the customer yet.");
        }

        Map<String, Object> otpRow = otpRows.getFirst();
        UUID otpId = (UUID) otpRow.get("id");
        Timestamp verifiedAtTs = (Timestamp) otpRow.get("verified_at");
        Timestamp consumedAtTs = (Timestamp) otpRow.get("consumed_at");
        Timestamp expiresAtTs = (Timestamp) otpRow.get("expires_at");
        int attempts = ((Number) otpRow.get("attempts_count")).intValue();
        int maxAttempts = ((Number) otpRow.get("max_attempts")).intValue();

        if (verifiedAtTs != null) {
            return new DeliveryOtpVerifyResult(bookingId, true, verifiedAtTs.toInstant());
        }
        if (consumedAtTs != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DELIVERY_OTP_ALREADY_USED",
                    "This delivery OTP has already been invalidated or used. Ask the customer for a new OTP.");
        }
        if (expiresAtTs.toInstant().isBefore(Instant.now())) {
            jdbc.update("UPDATE public.delivery_completion_otps SET consumed_at = NOW() WHERE id = ?", otpId);
            throw new ApiException(HttpStatus.BAD_REQUEST, "DELIVERY_OTP_EXPIRED",
                    "This delivery OTP has expired. Ask the customer to generate a new OTP.");
        }
        if (attempts >= maxAttempts) {
            jdbc.update("UPDATE public.delivery_completion_otps SET consumed_at = NOW() WHERE id = ?", otpId);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "DELIVERY_OTP_MAX_ATTEMPTS",
                    "Maximum delivery OTP attempts exceeded. Ask the customer to generate a new OTP.");
        }

        String storedHash = (String) otpRow.get("otp_hash");
        String salt = (String) otpRow.get("otp_salt");
        String candidateHash = CryptoUtils.hashOtp(cleanOtp, salt, properties.getAuth().getOtpHashPepper());

        if (!CryptoUtils.constantTimeEquals(storedHash, candidateHash)) {
            int nextAttempts = attempts + 1;
            jdbc.update(
                    "UPDATE public.delivery_completion_otps SET attempts_count = ?, " +
                            "consumed_at = CASE WHEN ? >= max_attempts THEN NOW() ELSE NULL END WHERE id = ?",
                    nextAttempts, nextAttempts, otpId
            );
            jdbc.update(
                    "INSERT INTO public.trip_tracking_events (booking_id, driver_id, event_type, description) " +
                            "VALUES (?, ?, 'DELIVERY_OTP_FAILED', ?)",
                    bookingId, driverId, "Failed delivery OTP attempt " + nextAttempts + " of " + maxAttempts
            );
            int remaining = Math.max(0, maxAttempts - nextAttempts);
            if (remaining == 0) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "DELIVERY_OTP_MAX_ATTEMPTS",
                        "Incorrect delivery OTP. Maximum attempts reached; ask the customer for a new OTP.");
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DELIVERY_OTP",
                    "Incorrect delivery OTP. " + remaining + " attempt" + (remaining == 1 ? "" : "s") + " remaining.");
        }

        Instant now = Instant.now();
        jdbc.update(
                "UPDATE public.delivery_completion_otps SET verified_at = ?, consumed_at = ?, attempts_count = attempts_count + 1 WHERE id = ?",
                Timestamp.from(now), Timestamp.from(now), otpId
        );
        jdbc.update(
                "INSERT INTO public.trip_tracking_events (booking_id, driver_id, event_type, description) " +
                        "VALUES (?, ?, 'DELIVERY_OTP_VERIFIED', 'Drop-off completion OTP verified by assigned agent')",
                bookingId, driverId
        );
        jdbc.update(
                "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                        "VALUES (?, ?::public.booking_status, ?::public.booking_status, ?, 'Delivery completion OTP verified')",
                bookingId, status, status, driverUserId
        );

        return new DeliveryOtpVerifyResult(bookingId, true, now);
    }

    /**
     * Enforces that if the customer requested a drop-off OTP for this booking,
     * the assigned driver must verify it before Proof of Delivery completes the trip.
     */
    public boolean requiresDeliveryOtpVerification(UUID bookingId) {
        if (jdbc == null) {
            return false;
        }
        try {
            Long totalOtps = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM public.delivery_completion_otps WHERE booking_id = ?",
                    Long.class, bookingId
            );
            if (totalOtps == null || totalOtps == 0L) {
                return false;
            }
            Long verifiedCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM public.delivery_completion_otps WHERE booking_id = ? AND verified_at IS NOT NULL",
                    Long.class, bookingId
            );
            return verifiedCount == null || verifiedCount == 0L;
        } catch (Exception ex) {
            // Gracefully skip if optional migration 20261228130001 has not yet been applied
            return false;
        }
    }

    private void requireDatabase() {
        if (jdbc == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DATABASE_UNAVAILABLE",
                    "Delivery OTP requires a database connection.");
        }
    }
}
