package com.logistics.platform.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.auth.util.CryptoUtils;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.dispatch.service.DispatchService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Razorpay TEST-mode payment service backed by Supabase PostgreSQL.
 * Enforces row-level locking, duplicate capture prevention, server-side HMAC
 * signature verification, webhook deduplication, amount/currency matching,
 * and audited SUPER_ADMIN refunds.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final JdbcTemplate jdbc;
    private final RazorpayClient razorpayClient;
    private final ObjectMapper objectMapper;
    private final DispatchService dispatchService;

    @Autowired
    public PaymentService(
            ObjectProvider<DataSource> dataSourceProvider,
            RazorpayClient razorpayClient,
            ObjectMapper objectMapper,
            ObjectProvider<DispatchService> dispatchServiceProvider
    ) {
        DataSource ds = dataSourceProvider.getIfAvailable();
        this.jdbc = ds != null ? new JdbcTemplate(ds) : null;
        this.razorpayClient = razorpayClient;
        this.objectMapper = objectMapper;
        this.dispatchService = dispatchServiceProvider != null ? dispatchServiceProvider.getIfAvailable() : null;
    }

    public PaymentService(
            JdbcTemplate jdbc,
            RazorpayClient razorpayClient,
            ObjectMapper objectMapper,
            DispatchService dispatchService
    ) {
        this.jdbc = jdbc;
        this.razorpayClient = razorpayClient;
        this.objectMapper = objectMapper;
        this.dispatchService = dispatchService;
    }

    public record OrderResponse(
            UUID paymentId,
            UUID bookingId,
            String razorpayOrderId,
            String razorpayKeyId,
            String mode,
            long amountPaise,
            BigDecimal amountInr,
            String currency
    ) {
    }

    public record PaymentView(
            UUID id,
            UUID bookingId,
            String bookingNumber,
            BigDecimal amountInr,
            String currency,
            String paymentMethod,
            String status,
            String razorpayOrderId,
            String razorpayPaymentId,
            boolean signatureVerified,
            String failureReason,
            Instant paidAt,
            Instant createdAt
    ) {
    }

    @Transactional
    public OrderResponse createOrderForBooking(UUID bookingId, UUID userId) {
        requireDatabase();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT b.id, b.booking_number, b.customer_id, b.status::TEXT AS status, " +
                "COALESCE(b.final_amount_inr, b.quoted_amount_inr) AS amount_inr, cp.user_id AS owner_user_id " +
                "FROM public.bookings b JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                "WHERE b.id = ? FOR UPDATE",
                bookingId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found.");
        }
        Map<String, Object> booking = rows.getFirst();
        if (!userId.equals(booking.get("owner_user_id"))) {
            throw new ForbiddenException("Only the booking owner can initiate payment.");
        }
        String bookingStatus = String.valueOf(booking.get("status"));
        if ("COMPLETED".equals(bookingStatus) || bookingStatus.startsWith("CANCELLED") || "EXPIRED".equals(bookingStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "BOOKING_NOT_PAYABLE",
                    "Cannot initiate payment for a " + bookingStatus.toLowerCase() + " booking.");
        }
        BigDecimal amountInr = (BigDecimal) booking.get("amount_inr");
        if (amountInr == null || amountInr.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "FARE_NOT_FINALIZED",
                    "Booking fare is not available yet. Configure pricing and route distance first.");
        }

        Long captured = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.payments WHERE booking_id = ? AND status = 'CAPTURED'::public.payment_status",
                Long.class, bookingId
        );
        if (captured != null && captured > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_COMPLETED",
                    "Payment for this booking has already been captured.");
        }

        RazorpayClient.RazorpayOrderResult order = razorpayClient.createOrder(
                amountInr,
                String.valueOf(booking.get("booking_number")),
                Map.of("booking_id", bookingId.toString(), "mode", razorpayClient.getMode())
        );

        UUID paymentId = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO public.payments (id, booking_id, customer_id, amount_inr, currency, payment_method, status, razorpay_order_id) " +
                "VALUES (?, ?, ?, ?, 'INR', 'RAZORPAY_UPI'::public.payment_method, 'PENDING'::public.payment_status, ?)",
                paymentId, bookingId, booking.get("customer_id"), amountInr, order.orderId()
        );

        return new OrderResponse(
                paymentId,
                bookingId,
                order.orderId(),
                razorpayClient.getPublicKeyId(),
                razorpayClient.getMode(),
                order.amountPaise(),
                amountInr,
                order.currency()
        );
    }

    @Transactional
    public PaymentView recordCodPayment(UUID bookingId, UUID userId) {
        requireDatabase();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT b.id, b.booking_number, b.customer_id, b.status::TEXT AS status, " +
                "COALESCE(b.final_amount_inr, b.quoted_amount_inr) AS amount_inr, cp.user_id AS owner_user_id " +
                "FROM public.bookings b JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                "WHERE b.id = ? FOR UPDATE",
                bookingId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found.");
        }
        Map<String, Object> booking = rows.getFirst();
        if (!userId.equals(booking.get("owner_user_id"))) {
            throw new ForbiddenException("Only the booking owner can confirm Cash on Delivery.");
        }
        String bookingStatus = String.valueOf(booking.get("status"));
        if ("COMPLETED".equals(bookingStatus) || bookingStatus.startsWith("CANCELLED") || "EXPIRED".equals(bookingStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "BOOKING_NOT_PAYABLE",
                    "Cannot select Cash on Delivery for a " + bookingStatus.toLowerCase() + " booking.");
        }
        BigDecimal amountInr = (BigDecimal) booking.get("amount_inr");
        if (amountInr == null || amountInr.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "FARE_NOT_FINALIZED",
                    "Booking fare is not available yet.");
        }

        Long captured = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.payments WHERE booking_id = ? AND status = 'CAPTURED'::public.payment_status",
                Long.class, bookingId
        );
        if (captured != null && captured > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_COMPLETED",
                    "Payment for this booking has already been captured.");
        }

        List<UUID> existingCodIds = jdbc.query(
                "SELECT id FROM public.payments " +
                "WHERE booking_id = ? AND payment_method = 'CASH_ON_DELIVERY'::public.payment_method " +
                "AND status = 'PENDING'::public.payment_status ORDER BY created_at DESC LIMIT 1",
                (rs, i) -> rs.getObject("id", UUID.class),
                bookingId
        );

        UUID paymentId;
        if (!existingCodIds.isEmpty()) {
            paymentId = existingCodIds.getFirst();
        } else {
            paymentId = UUID.randomUUID();
            jdbc.update(
                    "INSERT INTO public.payments (id, booking_id, customer_id, amount_inr, currency, payment_method, status, signature_verified) " +
                    "VALUES (?, ?, ?, ?, 'INR', 'CASH_ON_DELIVERY'::public.payment_method, 'PENDING'::public.payment_status, FALSE)",
                    paymentId, bookingId, booking.get("customer_id"), amountInr
            );
        }

        if ("DRAFT".equals(bookingStatus) || "REQUESTED".equals(bookingStatus)) {
            jdbc.update(
                    "UPDATE public.bookings SET status = 'SEARCHING_DRIVER'::public.booking_status WHERE id = ?",
                    bookingId
            );
            jdbc.update(
                    "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                    "VALUES (?, ?::public.booking_status, 'SEARCHING_DRIVER'::public.booking_status, ?, 'Cash on Delivery confirmed')",
                    bookingId, bookingStatus, userId
            );
            createNotification(userId, bookingId, "BOOKING", "Cash on Delivery Confirmed",
                    "Booking " + booking.get("booking_number") + " confirmed (Cash on Delivery). Looking for a nearby delivery partner.");
        }

        if (dispatchService != null) {
            try {
                dispatchService.dispatchBooking(bookingId, null);
            } catch (Exception ignored) {
                // Non-fatal: retry scheduler/manual assign handles dispatch
            }
        }

        return loadPaymentView(paymentId);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public PaymentView verifyPayment(UUID userId, String orderId, String paymentId, String signature) {
        requireDatabase();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT p.*, cp.user_id AS owner_user_id, b.status::TEXT AS booking_status, b.booking_number " +
                "FROM public.payments p " +
                "JOIN public.customer_profiles cp ON cp.id = p.customer_id " +
                "JOIN public.bookings b ON b.id = p.booking_id " +
                "WHERE p.razorpay_order_id = ? FOR UPDATE",
                orderId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Payment order not found.");
        }
        Map<String, Object> payment = rows.getFirst();
        if (!userId.equals(payment.get("owner_user_id"))) {
            throw new ForbiddenException("You do not have permission to verify this payment.");
        }

        String currentStatus = String.valueOf(payment.get("status"));
        if ("CAPTURED".equals(currentStatus) && Boolean.TRUE.equals(payment.get("signature_verified"))) {
            return loadPaymentView((UUID) payment.get("id"));
        }

        boolean valid = razorpayClient.verifyPaymentSignature(orderId, paymentId, signature);
        if (!valid) {
            jdbc.update(
                    "UPDATE public.payments SET status = 'FAILED'::public.payment_status, failure_reason = 'Invalid signature' WHERE id = ?",
                    payment.get("id")
            );
            createNotification(userId, (UUID) payment.get("booking_id"), "PAYMENT", "Payment Verification Failed",
                    "Payment verification failed for booking " + payment.get("booking_number") + ". Please retry payment.");
            com.logistics.platform.events.OperationalEventService.emit(
                    jdbc,
                    new com.logistics.platform.events.OperationalEventRequest(
                            "payment:verify_failed:" + payment.get("id") + ":" + paymentId,
                            "PAYMENT_VERIFICATION_FAILED",
                            com.logistics.platform.events.AdminEventCategory.PAYMENTS,
                            "WARNING",
                            userId,
                            "CUSTOMER",
                            (UUID) payment.get("booking_id"),
                            "PAYMENT",
                            (UUID) payment.get("id"),
                            "Payment Verification Failed — " + payment.get("booking_number"),
                            "Invalid Razorpay signature for booking " + payment.get("booking_number") + ".",
                            "/super-admin/payments",
                            Map.of("bookingNumber", String.valueOf(payment.get("booking_number")))
                    )
            );
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_SIGNATURE",
                    "Payment signature verification failed.");
        }

        UUID bookingId = (UUID) payment.get("booking_id");
        jdbc.update(
                "UPDATE public.payments SET status = 'CAPTURED'::public.payment_status, razorpay_payment_id = ?, " +
                "signature_verified = TRUE, paid_at = NOW(), failure_reason = NULL WHERE id = ?",
                paymentId, payment.get("id")
        );

        String bookingStatus = String.valueOf(payment.get("booking_status"));
        if ("DRAFT".equals(bookingStatus) || "REQUESTED".equals(bookingStatus)) {
            jdbc.update(
                    "UPDATE public.bookings SET status = 'SEARCHING_DRIVER'::public.booking_status WHERE id = ?",
                    bookingId
            );
            jdbc.update(
                    "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                    "VALUES (?, ?::public.booking_status, 'SEARCHING_DRIVER'::public.booking_status, ?, 'Razorpay test payment verified')",
                    bookingId, bookingStatus, userId
            );
        }

        createNotification(userId, bookingId, "PAYMENT", "Payment Confirmed",
                "Payment verified for booking " + payment.get("booking_number") + ". Looking for a nearby delivery partner.");
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "payment:captured:" + payment.get("id"),
                        "PAYMENT_CAPTURED",
                        com.logistics.platform.events.AdminEventCategory.PAYMENTS,
                        userId,
                        "CUSTOMER",
                        bookingId,
                        "PAYMENT",
                        (UUID) payment.get("id"),
                        "Payment Captured — " + payment.get("booking_number"),
                        "Verified payment received for booking " + payment.get("booking_number") + ".",
                        "/super-admin/payments",
                        Map.of("bookingNumber", String.valueOf(payment.get("booking_number")))
                )
        );

        if (dispatchService != null) {
            try {
                dispatchService.dispatchBooking(bookingId, null);
            } catch (Exception ignored) {
                // Non-fatal: retry scheduler/manual assign handles dispatch
            }
        }

        return loadPaymentView((UUID) payment.get("id"));
    }

    @Transactional
    public void processWebhook(String rawBody, String signatureHeader, String externalEventId) {
        // Verify HMAC signature BEFORE touching the database so unsigned requests always return 401
        boolean valid = razorpayClient.verifyWebhookSignature(rawBody, signatureHeader);
        if (!valid) {
            log.warn("Rejected Razorpay webhook with invalid HMAC signature.");
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_WEBHOOK_SIGNATURE", "Invalid webhook signature.");
        }
        requireDatabase();

        JsonNode root;
        try {
            root = objectMapper.readTree(rawBody);
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_WEBHOOK_PAYLOAD", "Malformed webhook payload.");
        }

        String eventType = root.path("event").asText("unknown");
        String eventId = (externalEventId != null && !externalEventId.isBlank())
                ? externalEventId.trim()
                : eventType + ":" + CryptoUtils.sha256Hex(rawBody);

        int inserted = jdbc.update(
                "INSERT INTO public.payment_webhook_events (provider, external_event_id, event_type, signature_valid, payload, processed) " +
                "VALUES ('RAZORPAY', ?, ?, TRUE, ?::jsonb, FALSE) ON CONFLICT (external_event_id) DO NOTHING",
                eventId, eventType, rawBody
        );
        if (inserted == 0) {
            return; // Deduplicated replay
        }

        JsonNode entity = root.path("payload").path("payment").path("entity");
        String orderId = entity.path("order_id").asText(null);
        String paymentId = entity.path("id").asText(null);
        long capturedPaise = entity.path("amount").asLong(-1L);
        String capturedCurrency = entity.path("currency").asText("");

        if (orderId != null && !orderId.isBlank()) {
            if ("payment.captured".equals(eventType)) {
                List<Map<String, Object>> payRows = jdbc.queryForList(
                        "SELECT p.id, p.booking_id, p.amount_inr, p.currency, p.status::TEXT AS status, " +
                        "b.status::TEXT AS booking_status, b.booking_number, cp.user_id AS owner_user_id " +
                        "FROM public.payments p " +
                        "JOIN public.bookings b ON b.id = p.booking_id " +
                        "JOIN public.customer_profiles cp ON cp.id = p.customer_id " +
                        "WHERE p.razorpay_order_id = ? FOR UPDATE",
                        orderId
                );
                if (!payRows.isEmpty()) {
                    Map<String, Object> pay = payRows.getFirst();
                    BigDecimal expectedInr = (BigDecimal) pay.get("amount_inr");
                    long expectedPaise = expectedInr.multiply(BigDecimal.valueOf(100))
                            .setScale(0, RoundingMode.HALF_UP).longValueExact();
                    String expectedCurrency = String.valueOf(pay.get("currency")).trim();

                    if (capturedPaise != expectedPaise || !expectedCurrency.equalsIgnoreCase(capturedCurrency)) {
                        log.warn("Razorpay webhook amount/currency mismatch for order {} (expected {} {}, got {} {}).",
                                orderId, expectedPaise, expectedCurrency, capturedPaise, capturedCurrency);
                        jdbc.update(
                                "UPDATE public.payment_webhook_events SET error_message = ? WHERE external_event_id = ?",
                                "Amount or currency mismatch", eventId
                        );
                        com.logistics.platform.events.OperationalEventService.emit(
                                jdbc,
                                new com.logistics.platform.events.OperationalEventRequest(
                                        "payment:mismatch:" + eventId,
                                        "PAYMENT_AMOUNT_MISMATCH",
                                        com.logistics.platform.events.AdminEventCategory.SYSTEM_ALERTS,
                                        "CRITICAL",
                                        null,
                                        "SYSTEM",
                                        (UUID) pay.get("booking_id"),
                                        "PAYMENT",
                                        (UUID) pay.get("id"),
                                        "Payment Amount Mismatch — " + pay.get("booking_number"),
                                        "Razorpay webhook amount/currency mismatch detected for order " + orderId + ".",
                                        "/super-admin/payments",
                                        Map.of("orderId", orderId)
                                )
                        );
                    } else if (!"CAPTURED".equals(String.valueOf(pay.get("status")))) {
                        UUID bookingId = (UUID) pay.get("booking_id");
                        UUID ownerUserId = (UUID) pay.get("owner_user_id");
                        jdbc.update(
                                "UPDATE public.payments SET status = 'CAPTURED'::public.payment_status, " +
                                "razorpay_payment_id = COALESCE(razorpay_payment_id, ?), signature_verified = TRUE, " +
                                "paid_at = COALESCE(paid_at, NOW()) WHERE id = ?",
                                paymentId, pay.get("id")
                        );
                        String bookingStatus = String.valueOf(pay.get("booking_status"));
                        if ("DRAFT".equals(bookingStatus) || "REQUESTED".equals(bookingStatus)) {
                            jdbc.update(
                                    "UPDATE public.bookings SET status = 'SEARCHING_DRIVER'::public.booking_status WHERE id = ?",
                                    bookingId
                            );
                            jdbc.update(
                                    "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                                    "VALUES (?, ?::public.booking_status, 'SEARCHING_DRIVER'::public.booking_status, NULL, 'Razorpay webhook payment captured')",
                                    bookingId, bookingStatus
                            );
                        }
                        createNotification(ownerUserId, bookingId, "PAYMENT", "Payment Confirmed",
                                "Payment received for booking " + pay.get("booking_number") + ". Looking for a nearby delivery partner.");
                        com.logistics.platform.events.OperationalEventService.emit(
                                jdbc,
                                com.logistics.platform.events.OperationalEventRequest.info(
                                        "payment:captured:" + pay.get("id"),
                                        "PAYMENT_CAPTURED",
                                        com.logistics.platform.events.AdminEventCategory.PAYMENTS,
                                        ownerUserId,
                                        "SYSTEM",
                                        bookingId,
                                        "PAYMENT",
                                        (UUID) pay.get("id"),
                                        "Payment Captured — " + pay.get("booking_number"),
                                        "Webhook confirmed payment for booking " + pay.get("booking_number") + ".",
                                        "/super-admin/payments",
                                        Map.of("bookingNumber", String.valueOf(pay.get("booking_number")))
                                )
                        );
                        if (dispatchService != null) {
                            try {
                                dispatchService.dispatchBooking(bookingId, null);
                            } catch (Exception ignored) {
                                // Non-fatal
                            }
                        }
                    }
                }
            } else if ("payment.failed".equals(eventType)) {
                String errorDesc = entity.path("error_description").asText("Payment failed");
                jdbc.update(
                        "UPDATE public.payments SET status = 'FAILED'::public.payment_status, failure_reason = ? " +
                                "WHERE razorpay_order_id = ? AND status = 'PENDING'::public.payment_status",
                        errorDesc, orderId
                );
                List<Map<String, Object>> failedRows = jdbc.queryForList(
                        "SELECT p.booking_id, b.booking_number, cp.user_id AS owner_user_id " +
                                "FROM public.payments p " +
                                "JOIN public.bookings b ON b.id = p.booking_id " +
                                "JOIN public.customer_profiles cp ON cp.id = p.customer_id " +
                                "WHERE p.razorpay_order_id = ?",
                        orderId
                );
                if (!failedRows.isEmpty()) {
                    Map<String, Object> f = failedRows.getFirst();
                    createNotification((UUID) f.get("owner_user_id"), (UUID) f.get("booking_id"), "PAYMENT",
                            "Payment Failed", "Payment failed for booking " + f.get("booking_number") + ": " + errorDesc);
                    com.logistics.platform.events.OperationalEventService.emit(
                            jdbc,
                            new com.logistics.platform.events.OperationalEventRequest(
                                    "payment:failed:" + eventId,
                                    "PAYMENT_FAILED",
                                    com.logistics.platform.events.AdminEventCategory.PAYMENTS,
                                    "WARNING",
                                    (UUID) f.get("owner_user_id"),
                                    "SYSTEM",
                                    (UUID) f.get("booking_id"),
                                    "PAYMENT",
                                    null,
                                    "Payment Failed — " + f.get("booking_number"),
                                    "Payment failed for booking " + f.get("booking_number") + ": " + errorDesc,
                                    "/super-admin/payments",
                                    Map.of("orderId", orderId)
                            )
                    );
                }
            }
        }

        jdbc.update(
                "UPDATE public.payment_webhook_events SET processed = TRUE, processed_at = NOW() WHERE external_event_id = ?",
                eventId
        );
    }

    @Transactional(readOnly = true)
    public List<PaymentView> listCustomerPayments(UUID userId) {
        requireDatabase();
        return jdbc.query(
                "SELECT p.id, p.booking_id, b.booking_number, p.amount_inr, p.currency, p.payment_method::TEXT AS payment_method, p.status::TEXT AS status, " +
                "p.razorpay_order_id, p.razorpay_payment_id, p.signature_verified, p.failure_reason, p.paid_at, p.created_at " +
                "FROM public.payments p " +
                "JOIN public.customer_profiles cp ON cp.id = p.customer_id " +
                "JOIN public.bookings b ON b.id = p.booking_id " +
                "WHERE cp.user_id = ? ORDER BY p.created_at DESC LIMIT 50",
                (rs, i) -> new PaymentView(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("booking_number"),
                        rs.getBigDecimal("amount_inr"),
                        rs.getString("currency"),
                        rs.getString("payment_method"),
                        rs.getString("status"),
                        rs.getString("razorpay_order_id"),
                        rs.getString("razorpay_payment_id"),
                        rs.getBoolean("signature_verified"),
                        rs.getString("failure_reason"),
                        toInstant(rs.getTimestamp("paid_at")),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                userId
        );
    }

    @Transactional
    public void refundPayment(UUID paymentId, BigDecimal amountInr, String reason, UUID adminUserId) {
        requireDatabase();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, razorpay_payment_id, amount_inr, status::TEXT AS status FROM public.payments WHERE id = ? FOR UPDATE",
                paymentId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Payment not found.");
        }
        Map<String, Object> payment = rows.getFirst();
        String currentStatus = String.valueOf(payment.get("status"));
        if (!"CAPTURED".equals(currentStatus) && !"PARTIALLY_REFUNDED".equals(currentStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_REFUNDABLE",
                    "Only captured or partially refunded payments can be refunded.");
        }
        String rzpPaymentId = (String) payment.get("razorpay_payment_id");
        if (rzpPaymentId == null || rzpPaymentId.isBlank()) {
            throw new ApiException(HttpStatus.CONFLICT, "RAZORPAY_PAYMENT_ID_MISSING",
                    "This payment does not have a verified Razorpay payment ID and cannot be refunded through Razorpay.");
        }
        BigDecimal capturedAmount = (BigDecimal) payment.get("amount_inr");
        BigDecimal alreadyRefunded = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount_inr), 0) FROM public.payment_refunds WHERE payment_id = ? AND status IN ('INITIATED','PROCESSED')",
                BigDecimal.class, paymentId
        );
        BigDecimal remaining = capturedAmount.subtract(alreadyRefunded != null ? alreadyRefunded : BigDecimal.ZERO);
        if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_REFUNDED", "This payment has already been fully refunded.");
        }
        BigDecimal refundAmount = (amountInr != null && amountInr.compareTo(BigDecimal.ZERO) > 0) ? amountInr : remaining;
        if (refundAmount.compareTo(remaining) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REFUND_AMOUNT",
                    "Refund exceeds remaining refundable amount (INR " + remaining + ").");
        }

        RazorpayClient.RazorpayRefundResult refund = razorpayClient.createRefund(rzpPaymentId, refundAmount, reason);
        String nextStatus = refundAmount.compareTo(remaining) == 0 ? "REFUNDED" : "PARTIALLY_REFUNDED";

        jdbc.update(
                "INSERT INTO public.payment_refunds (payment_id, razorpay_refund_id, amount_inr, status, reason, initiated_by, processed_at) " +
                "VALUES (?, ?, ?, 'PROCESSED', ?, ?, NOW())",
                paymentId, refund.refundId(), refundAmount, reason, adminUserId
        );
        jdbc.update("UPDATE public.payments SET status = ?::public.payment_status WHERE id = ?", nextStatus, paymentId);
        jdbc.update(
                "INSERT INTO public.admin_audit_logs (admin_user_id, action, resource_type, resource_id, reason) " +
                "VALUES (?, 'PAYMENT_REFUND', 'PAYMENT', ?, ?)",
                adminUserId, paymentId, reason
        );
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "payment:refund:" + refund.refundId(),
                        "PAYMENT_REFUNDED",
                        com.logistics.platform.events.AdminEventCategory.PAYMENTS,
                        adminUserId,
                        "SUPER_ADMIN",
                        null,
                        "PAYMENT",
                        paymentId,
                        "Payment Refunded — INR " + refundAmount,
                        "Refund (" + nextStatus + ") processed for payment " + paymentId + ". Reason: " + reason,
                        "/super-admin/payments",
                        Map.of("amountInr", refundAmount.toPlainString(), "status", nextStatus)
                )
        );
    }

    private void createNotification(UUID recipientId, UUID bookingId, String category, String title, String body) {
        if (recipientId == null || jdbc == null) {
            return;
        }
        jdbc.update(
                "INSERT INTO public.notifications (recipient_id, booking_id, channel, category, title, body) " +
                "VALUES (?, ?, 'IN_APP', ?, ?, ?)",
                recipientId, bookingId, category, title, body
        );
    }

    private PaymentView loadPaymentView(UUID paymentId) {
        return jdbc.queryForObject(
                "SELECT p.id, p.booking_id, b.booking_number, p.amount_inr, p.currency, p.payment_method::TEXT AS payment_method, p.status::TEXT AS status, " +
                "p.razorpay_order_id, p.razorpay_payment_id, p.signature_verified, p.failure_reason, p.paid_at, p.created_at " +
                "FROM public.payments p JOIN public.bookings b ON b.id = p.booking_id WHERE p.id = ?",
                (rs, i) -> new PaymentView(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("booking_number"),
                        rs.getBigDecimal("amount_inr"),
                        rs.getString("currency"),
                        rs.getString("payment_method"),
                        rs.getString("status"),
                        rs.getString("razorpay_order_id"),
                        rs.getString("razorpay_payment_id"),
                        rs.getBoolean("signature_verified"),
                        rs.getString("failure_reason"),
                        toInstant(rs.getTimestamp("paid_at")),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                paymentId
        );
    }

    private void requireDatabase() {
        if (jdbc == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DATABASE_UNAVAILABLE",
                    "Payment service requires a database connection.");
        }
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }
}
