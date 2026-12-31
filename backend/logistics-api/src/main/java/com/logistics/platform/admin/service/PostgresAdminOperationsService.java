package com.logistics.platform.admin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.admin.dto.AdminDtos.AuditLogDto;
import com.logistics.platform.admin.dto.AdminDtos.BookingSummaryDto;
import com.logistics.platform.admin.dto.AdminDtos.DisputeDto;
import com.logistics.platform.admin.dto.AdminDtos.DriverDocumentDto;
import com.logistics.platform.admin.dto.AdminDtos.SupportTicketDto;
import com.logistics.platform.admin.dto.AdminDtos.VehicleSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AddSupportMessageRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.AdminAgentDetailDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AdminAgentSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AdminUserDetailDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AdminUserSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AgentEarningSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AgentPayoutDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AgentPerformanceBriefDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AgentReviewDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AnnouncementDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AssignAgentRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.BroadcastNotificationRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.BroadcastResultDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.CreateAnnouncementRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.DashboardOverviewDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.DeliveryVerificationDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.DisputeDetailDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.DisputeEvidenceDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.DisputeHistoryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.InitiateRefundRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.LiveTrackingItemDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.MaskedBankAccountDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PaymentDetailDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PaymentSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PayoutSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PendingApprovalDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PricingRuleDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.RecentPaymentBriefDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.RecentRegistrationDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.RefundDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.ReportAgentRowDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.ReportsSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.StatusCountDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.SupportMessageDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.SupportTicketDetailDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.SystemHealthDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.TimeSeriesPointDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateDisputeRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateSettingRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateSupportTicketRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpsertPricingRuleRequest;
import com.logistics.platform.common.constants.TwoWheelerCategory;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.common.response.PageResponse;
import org.springframework.core.env.Environment;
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
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * PostgreSQL-backed Super Admin Control Centre operations service aligned with
 * the canonical Parcel Mithra schema under {@code database/supabase/migrations/}.
 */
public class PostgresAdminOperationsService implements AdminOperationsService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final long STALE_LOCATION_MINUTES = 10L;
    private static final Pattern FORBIDDEN_SETTING_KEY = Pattern.compile(
            "(?i)(secret|password|token|api[_-]?key|service[_-]?role|private[_-]?key|webhook[_-]?secret|credential)"
    );
    private static final Set<String> TERMINAL_BOOKING_STATUSES = Set.of(
            "COMPLETED", "CANCELLED_BY_CUSTOMER", "CANCELLED_BY_DRIVER", "CANCELLED_BY_ADMIN", "EXPIRED"
    );
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final Environment environment;

    public PostgresAdminOperationsService(DataSource dataSource, ObjectMapper objectMapper, Environment environment) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.objectMapper = objectMapper;
        this.environment = environment;
    }

    // ── A. Dashboard Overview ─────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public DashboardOverviewDto getDashboardOverview(int days) {
        int safeDays = Math.max(7, Math.min(days, 90));
        long totalCustomers = count("SELECT COUNT(DISTINCT user_id) FROM public.user_roles WHERE role = 'CUSTOMER'");
        long totalAgents = count("SELECT COUNT(*) FROM public.driver_profiles");
        long totalVehicles = count("SELECT COUNT(*) FROM public.vehicles WHERE is_active = TRUE");
        long activeAgents = count("SELECT COUNT(*) FROM public.driver_profiles WHERE is_active = TRUE AND availability_status IN ('ONLINE','ON_TRIP')");
        long availableAgents = count("SELECT COUNT(*) FROM public.driver_profiles WHERE is_active = TRUE AND kyc_status = 'APPROVED' AND availability_status = 'ONLINE'");
        long verifiedAgents = count("SELECT COUNT(*) FROM public.driver_profiles WHERE kyc_status = 'APPROVED'");
        long pendingAgentVerification = count("SELECT COUNT(*) FROM public.driver_profiles WHERE kyc_status = 'PENDING'");
        long totalBookings = count("SELECT COUNT(*) FROM public.bookings");
        long todaysBookings = count("SELECT COUNT(*) FROM public.bookings WHERE created_at >= DATE_TRUNC('day', NOW())");
        long pendingBookings = count("SELECT COUNT(*) FROM public.bookings WHERE status IN ('DRAFT','REQUESTED','SEARCHING_DRIVER')");
        long completedDeliveries = count("SELECT COUNT(*) FROM public.bookings WHERE status = 'COMPLETED'");
        long cancelledBookings = count("SELECT COUNT(*) FROM public.bookings WHERE status IN ('CANCELLED_BY_CUSTOMER','CANCELLED_BY_DRIVER','CANCELLED_BY_ADMIN')");
        long activeDeliveries = count("SELECT COUNT(*) FROM public.bookings WHERE status IN ('DRIVER_ASSIGNED','DRIVER_ARRIVED_PICKUP','LOADING','IN_TRANSIT','ARRIVED_DROP')");
        BigDecimal totalRevenue = decimal("SELECT COALESCE(SUM(amount_inr), 0) FROM public.payments WHERE status = 'CAPTURED' AND signature_verified = TRUE");
        BigDecimal todaysRevenue = decimal("SELECT COALESCE(SUM(amount_inr), 0) FROM public.payments WHERE status = 'CAPTURED' AND signature_verified = TRUE AND paid_at >= DATE_TRUNC('day', NOW())");
        long pendingPayments = count("SELECT COUNT(*) FROM public.payments WHERE status IN ('PENDING','AUTHORIZED')");
        long successfulPayments = count("SELECT COUNT(*) FROM public.payments WHERE status = 'CAPTURED' AND signature_verified = TRUE");
        long refundRequests = count("SELECT COUNT(*) FROM public.payment_refunds WHERE status = 'INITIATED'");
        long openDisputes = count("SELECT COUNT(*) FROM public.disputes WHERE status IN ('OPEN','UNDER_REVIEW')");
        BigDecimal commission = decimal("SELECT COALESCE(SUM(ABS(amount_inr)), 0) FROM public.driver_earnings WHERE entry_type = 'PLATFORM_COMMISSION'");
        BigDecimal payouts = tableExists("driver_payouts")
                ? decimal("SELECT COALESCE(SUM(amount_inr), 0) FROM public.driver_payouts WHERE status = 'PROCESSED'")
                : BigDecimal.ZERO;
        long pendingVehicleApprovals = count("SELECT COUNT(*) FROM public.vehicles WHERE compliance_status = 'PENDING'");
        long pendingBankApprovals = tableExists("driver_bank_accounts")
                ? count("SELECT COUNT(*) FROM public.driver_bank_accounts WHERE verification_status = 'PENDING'")
                : 0L;
        BigDecimal outstandingCodInr = columnExists("driver_profiles", "cash_due_inr")
                ? decimal("SELECT COALESCE(SUM(cash_due_inr), 0) FROM public.driver_profiles WHERE cash_due_inr > 0")
                : BigDecimal.ZERO;
        long pendingPayouts = tableExists("driver_payouts")
                ? count("SELECT COUNT(*) FROM public.driver_payouts WHERE status IN ('INITIATED','PROCESSING')")
                : 0L;
        long openSupportTickets = count("SELECT COUNT(*) FROM public.support_tickets WHERE status IN ('OPEN','IN_PROGRESS','WAITING_USER')");

        List<TimeSeriesPointDto> series = buildDailySeries(LocalDate.now(ZoneOffset.UTC).minusDays(safeDays - 1L), LocalDate.now(ZoneOffset.UTC));
        List<StatusCountDto> distribution = jdbc.query(
                "SELECT status::TEXT AS st, COUNT(*) AS cnt FROM public.bookings GROUP BY status ORDER BY cnt DESC",
                (rs, i) -> new StatusCountDto(rs.getString("st"), rs.getLong("cnt"))
        );

        List<BookingSummaryDto> recentBookings = jdbc.query(
                bookingSelectSql("") + " ORDER BY b.created_at DESC LIMIT 8",
                this::mapBookingSummary
        );
        List<RecentPaymentBriefDto> recentPayments = jdbc.query(
                "SELECT p.id, p.booking_id, b.booking_number, p.amount_inr, p.payment_method::TEXT, p.status::TEXT, " +
                "p.signature_verified, p.created_at FROM public.payments p JOIN public.bookings b ON b.id = p.booking_id " +
                "ORDER BY p.created_at DESC LIMIT 8",
                (rs, i) -> new RecentPaymentBriefDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("booking_number"),
                        rs.getBigDecimal("amount_inr"),
                        rs.getString("payment_method"),
                        rs.getString("status"),
                        rs.getBoolean("signature_verified"),
                        toInstant(rs.getTimestamp("created_at"))
                )
        );
        List<RecentRegistrationDto> recentRegs = jdbc.query(
                "SELECT p.id, p.full_name, p.phone, " +
                "COALESCE((SELECT ur.role::TEXT FROM public.user_roles ur WHERE ur.user_id = p.id ORDER BY ur.created_at ASC LIMIT 1), 'CUSTOMER') AS role, " +
                "p.account_status::TEXT, p.created_at FROM public.profiles p ORDER BY p.created_at DESC LIMIT 8",
                (rs, i) -> new RecentRegistrationDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("full_name"),
                        maskPhone(rs.getString("phone")),
                        rs.getString("role"),
                        rs.getString("account_status"),
                        toInstant(rs.getTimestamp("created_at"))
                )
        );
        List<PendingApprovalDto> pendingApprovals = jdbc.query(
                "SELECT d.id, d.driver_id, p.full_name AS driver_name, 'DRIVER_KYC' AS item_type, " +
                "d.document_type::TEXT, d.verification_status::TEXT, d.created_at " +
                "FROM public.driver_documents d " +
                "JOIN public.driver_profiles dp ON dp.id = d.driver_id " +
                "JOIN public.profiles p ON p.id = dp.user_id " +
                "WHERE d.verification_status = 'PENDING' ORDER BY d.created_at ASC LIMIT 8",
                (rs, i) -> new PendingApprovalDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getString("driver_name"),
                        rs.getString("item_type"),
                        rs.getString("document_type"),
                        rs.getString("verification_status"),
                        toInstant(rs.getTimestamp("created_at"))
                )
        );
        List<AuditLogDto> recentAudit = jdbc.query(
                "SELECT id, admin_user_id, action, resource_type, resource_id, reason, metadata::TEXT AS metadata_json, created_at " +
                "FROM public.admin_audit_logs ORDER BY created_at DESC LIMIT 8",
                this::mapAuditLog
        );

        return new DashboardOverviewDto(
                totalCustomers, totalAgents, totalVehicles, activeAgents, availableAgents, verifiedAgents, pendingAgentVerification,
                totalBookings, todaysBookings, pendingBookings, completedDeliveries, cancelledBookings, activeDeliveries,
                totalRevenue, todaysRevenue, pendingPayments, successfulPayments, refundRequests, openDisputes, commission, payouts,
                series, distribution, recentBookings, recentPayments, recentRegs, pendingApprovals, recentAudit,
                pendingVehicleApprovals, pendingBankApprovals, outstandingCodInr, pendingPayouts, openSupportTickets
        );
    }

    // ── B. User Management ────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserSummaryDto> listUsers(String search, String role, String status, String sort, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        if (hasText(search)) {
            String pat = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(p.full_name) LIKE ? OR LOWER(COALESCE(p.email,'')) LIKE ? OR COALESCE(p.phone,'') LIKE ? OR p.id::TEXT LIKE ?) ");
            params.add(pat);
            params.add(pat);
            params.add(pat);
            params.add(pat);
        }
        if (hasText(role)) {
            where.append(" AND EXISTS (SELECT 1 FROM public.user_roles ur2 WHERE ur2.user_id = p.id AND ur2.role::TEXT = ?) ");
            params.add(role.trim().toUpperCase(Locale.ROOT));
        }
        if (hasText(status)) {
            where.append(" AND p.account_status::TEXT = ? ");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }

        String orderBy = switch (sort != null ? sort.trim().toLowerCase(Locale.ROOT) : "created_desc") {
            case "created_asc" -> "p.created_at ASC";
            case "name_asc" -> "p.full_name ASC";
            case "name_desc" -> "p.full_name DESC";
            default -> "p.created_at DESC";
        };

        long total = countWithParams("SELECT COUNT(*) FROM public.profiles p " + where, params);
        List<Object> qp = new ArrayList<>(params);
        qp.add(safeSize);
        qp.add(safePage * safeSize);

        List<AdminUserSummaryDto> items = jdbc.query(
                "SELECT p.id, p.full_name, p.email, p.phone, " +
                "COALESCE((SELECT ur.role::TEXT FROM public.user_roles ur WHERE ur.user_id = p.id ORDER BY CASE ur.role::TEXT WHEN 'SUPER_ADMIN' THEN 1 WHEN 'DRIVER' THEN 2 ELSE 3 END LIMIT 1), 'CUSTOMER') AS primary_role, " +
                "p.account_status::TEXT, " +
                "(p.phone IS NOT NULL AND char_length(btrim(p.phone)) >= 10) AS phone_verified, " +
                "(SELECT COUNT(*) FROM public.bookings b JOIN public.customer_profiles cp ON cp.id = b.customer_id WHERE cp.user_id = p.id) AS bookings_count, " +
                "p.created_at FROM public.profiles p " + where + " ORDER BY " + orderBy + " LIMIT ? OFFSET ?",
                (rs, i) -> new AdminUserSummaryDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("full_name"),
                        rs.getString("email"),
                        rs.getString("phone"),
                        rs.getString("primary_role"),
                        rs.getString("account_status"),
                        rs.getBoolean("phone_verified"),
                        rs.getLong("bookings_count"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                qp.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUserDetailDto getUserDetail(UUID userId) {
        List<AdminUserSummaryDto> rows = jdbc.query(
                "SELECT p.id, p.full_name, p.email, p.phone, " +
                "COALESCE((SELECT ur.role::TEXT FROM public.user_roles ur WHERE ur.user_id = p.id ORDER BY CASE ur.role::TEXT WHEN 'SUPER_ADMIN' THEN 1 WHEN 'DRIVER' THEN 2 ELSE 3 END LIMIT 1), 'CUSTOMER') AS primary_role, " +
                "p.account_status::TEXT, (p.phone IS NOT NULL AND char_length(btrim(p.phone)) >= 10) AS phone_verified, " +
                "(SELECT COUNT(*) FROM public.bookings b JOIN public.customer_profiles cp ON cp.id = b.customer_id WHERE cp.user_id = p.id) AS bookings_count, " +
                "p.created_at FROM public.profiles p WHERE p.id = ?",
                (rs, i) -> new AdminUserSummaryDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("full_name"),
                        rs.getString("email"),
                        rs.getString("phone"),
                        rs.getString("primary_role"),
                        rs.getString("account_status"),
                        rs.getBoolean("phone_verified"),
                        rs.getLong("bookings_count"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                userId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("User not found: " + userId);
        }
        List<String> roles = jdbc.query(
                "SELECT role::TEXT FROM public.user_roles WHERE user_id = ? ORDER BY role::TEXT",
                (rs, i) -> rs.getString(1),
                userId
        );
        List<BookingSummaryDto> bookings = jdbc.query(
                bookingSelectSql("WHERE cp.user_id = ?") + " ORDER BY b.created_at DESC LIMIT 20",
                this::mapBookingSummary,
                userId
        );
        List<PaymentSummaryDto> payments = jdbc.query(
                paymentSelectSql("WHERE cp.user_id = ?") + " ORDER BY pay.created_at DESC LIMIT 20",
                this::mapPaymentSummary,
                userId
        );
        List<AgentPerformanceBriefDto> perfRows = jdbc.query(
                "SELECT d.id, d.kyc_status::TEXT, d.availability_status::TEXT, d.rating_avg, d.completed_trips_count, " +
                "(SELECT COUNT(*) FROM public.bookings b WHERE b.driver_id = d.id AND b.status = 'CANCELLED_BY_DRIVER') AS cancelled_count, " +
                "(SELECT COALESCE(SUM(CASE WHEN e.entry_type IN ('TRIP_PAYOUT','BONUS','ADJUSTMENT') THEN e.amount_inr ELSE 0 END), 0) FROM public.driver_earnings e WHERE e.driver_id = d.id) AS earnings " +
                "FROM public.driver_profiles d WHERE d.user_id = ?",
                (rs, i) -> new AgentPerformanceBriefDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("kyc_status"),
                        rs.getString("availability_status"),
                        rs.getBigDecimal("rating_avg"),
                        rs.getInt("completed_trips_count"),
                        rs.getLong("cancelled_count"),
                        rs.getBigDecimal("earnings")
                ),
                userId
        );
        return new AdminUserDetailDto(rows.getFirst(), roles, bookings, payments, perfRows.isEmpty() ? null : perfRows.getFirst());
    }

    @Override
    @Transactional
    public void updateUserStatus(UUID targetUserId, String status, String reason, UUID adminUserId) {
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (targetUserId.equals(adminUserId) && !"ACTIVE".equals(normalized)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SELF_SUSPENSION_FORBIDDEN",
                    "Administrators cannot suspend or deactivate their own account.");
        }
        int updated = jdbc.update(
                "UPDATE public.profiles SET account_status = ?::public.account_status WHERE id = ?",
                normalized, targetUserId
        );
        if (updated == 0) {
            throw new ResourceNotFoundException("User not found: " + targetUserId);
        }
        recordAudit(adminUserId, "UPDATE_USER_STATUS", "USER", targetUserId, reason,
                Map.of("newStatus", normalized));
    }

    @Override
    @Transactional
    public void updateUserRole(UUID targetUserId, String role, String reason, UUID adminUserId) {
        if (targetUserId.equals(adminUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SELF_ROLE_MODIFICATION_FORBIDDEN",
                    "Administrators are strictly prohibited from modifying their own role.");
        }
        String normalizedRole = role.trim().toUpperCase(Locale.ROOT);
        long exists = countWithParams("SELECT COUNT(*) FROM public.profiles WHERE id = ?", List.of(targetUserId));
        if (exists == 0) {
            throw new ResourceNotFoundException("User not found: " + targetUserId);
        }
        List<String> previousRoles = jdbc.query(
                "SELECT role::TEXT FROM public.user_roles WHERE user_id = ?",
                (rs, i) -> rs.getString(1),
                targetUserId
        );
        jdbc.update("DELETE FROM public.user_roles WHERE user_id = ?", targetUserId);
        jdbc.update(
                "INSERT INTO public.user_roles (user_id, role, assigned_by) VALUES (?, ?::public.app_role, ?)",
                targetUserId, normalizedRole, adminUserId
        );
        recordAudit(adminUserId, "UPDATE_USER_ROLE", "USER_ROLE", targetUserId, reason,
                Map.of("previousRoles", previousRoles, "newRole", normalizedRole));
    }

    // ── C. Agent Management ───────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminAgentSummaryDto> listAgents(String search, String kycStatus, String availability, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        if (hasText(search)) {
            String pat = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(p.full_name) LIKE ? OR COALESCE(p.phone,'') LIKE ? OR LOWER(COALESCE(d.license_number,'')) LIKE ? OR LOWER(COALESCE(d.operating_city,'')) LIKE ?) ");
            params.add(pat);
            params.add(pat);
            params.add(pat);
            params.add(pat);
        }
        if (hasText(kycStatus)) {
            where.append(" AND d.kyc_status::TEXT = ? ");
            params.add(kycStatus.trim().toUpperCase(Locale.ROOT));
        }
        if (hasText(availability)) {
            where.append(" AND d.availability_status::TEXT = ? ");
            params.add(availability.trim().toUpperCase(Locale.ROOT));
        }
        long total = countWithParams("SELECT COUNT(*) FROM public.driver_profiles d JOIN public.profiles p ON p.id = d.user_id " + where, params);
        List<Object> qp = new ArrayList<>(params);
        qp.add(safeSize);
        qp.add(safePage * safeSize);

        boolean hasBankTable = tableExists("driver_bank_accounts");
        String bankExpr = hasBankTable
                ? "(SELECT ba.verification_status::TEXT FROM public.driver_bank_accounts ba WHERE ba.driver_id = d.id LIMIT 1)"
                : "'NOT_SUBMITTED'";

        List<AdminAgentSummaryDto> items = jdbc.query(
                "SELECT d.id, d.user_id, p.full_name, p.email, p.phone, d.license_number, d.kyc_status::TEXT, " +
                "d.availability_status::TEXT, d.operating_city, d.rating_avg, " +
                "(SELECT COUNT(*) FROM public.bookings b WHERE b.driver_id = d.id) AS assigned_count, " +
                "d.completed_trips_count, " +
                "(SELECT COUNT(*) FROM public.bookings b WHERE b.driver_id = d.id AND b.status = 'CANCELLED_BY_DRIVER') AS cancelled_count, " +
                "(SELECT COALESCE(SUM(CASE WHEN e.entry_type IN ('TRIP_PAYOUT','BONUS','ADJUSTMENT') THEN e.amount_inr ELSE 0 END), 0) FROM public.driver_earnings e WHERE e.driver_id = d.id) AS earnings, " +
                "d.is_active, " + bankExpr + " AS bank_status, " +
                "(SELECT MAX(tl.recorded_at) FROM public.trip_locations tl WHERE tl.driver_id = d.id) AS last_loc_at, " +
                "d.created_at FROM public.driver_profiles d JOIN public.profiles p ON p.id = d.user_id " + where +
                " ORDER BY d.created_at DESC LIMIT ? OFFSET ?",
                (rs, i) -> new AdminAgentSummaryDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("user_id", UUID.class),
                        rs.getString("full_name"),
                        rs.getString("email"),
                        rs.getString("phone"),
                        rs.getString("license_number"),
                        rs.getString("kyc_status"),
                        rs.getString("availability_status"),
                        rs.getString("operating_city"),
                        rs.getBigDecimal("rating_avg"),
                        rs.getLong("assigned_count"),
                        rs.getInt("completed_trips_count"),
                        rs.getLong("cancelled_count"),
                        rs.getBigDecimal("earnings"),
                        rs.getBoolean("is_active"),
                        rs.getString("bank_status"),
                        toInstant(rs.getTimestamp("last_loc_at")),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                qp.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminAgentDetailDto getAgentDetail(UUID driverId) {
        // Query exact agent row
        boolean hasBankTable = tableExists("driver_bank_accounts");
        String bankExpr = hasBankTable
                ? "(SELECT ba.verification_status::TEXT FROM public.driver_bank_accounts ba WHERE ba.driver_id = d.id LIMIT 1)"
                : "'NOT_SUBMITTED'";
        List<AdminAgentSummaryDto> rows = jdbc.query(
                "SELECT d.id, d.user_id, p.full_name, p.email, p.phone, d.license_number, d.kyc_status::TEXT, " +
                "d.availability_status::TEXT, d.operating_city, d.rating_avg, " +
                "(SELECT COUNT(*) FROM public.bookings b WHERE b.driver_id = d.id) AS assigned_count, " +
                "d.completed_trips_count, " +
                "(SELECT COUNT(*) FROM public.bookings b WHERE b.driver_id = d.id AND b.status = 'CANCELLED_BY_DRIVER') AS cancelled_count, " +
                "(SELECT COALESCE(SUM(CASE WHEN e.entry_type IN ('TRIP_PAYOUT','BONUS','ADJUSTMENT') THEN e.amount_inr ELSE 0 END), 0) FROM public.driver_earnings e WHERE e.driver_id = d.id) AS earnings, " +
                "d.is_active, " + bankExpr + " AS bank_status, " +
                "(SELECT MAX(tl.recorded_at) FROM public.trip_locations tl WHERE tl.driver_id = d.id) AS last_loc_at, " +
                "d.created_at FROM public.driver_profiles d JOIN public.profiles p ON p.id = d.user_id WHERE d.id = ?",
                (rs, i) -> new AdminAgentSummaryDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("user_id", UUID.class),
                        rs.getString("full_name"),
                        rs.getString("email"),
                        rs.getString("phone"),
                        rs.getString("license_number"),
                        rs.getString("kyc_status"),
                        rs.getString("availability_status"),
                        rs.getString("operating_city"),
                        rs.getBigDecimal("rating_avg"),
                        rs.getLong("assigned_count"),
                        rs.getInt("completed_trips_count"),
                        rs.getLong("cancelled_count"),
                        rs.getBigDecimal("earnings"),
                        rs.getBoolean("is_active"),
                        rs.getString("bank_status"),
                        toInstant(rs.getTimestamp("last_loc_at")),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                driverId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Agent not found: " + driverId);
        }
        MaskedBankAccountDto bank = null;
        if (hasBankTable) {
            List<MaskedBankAccountDto> bankRows = jdbc.query(
                    "SELECT account_holder_name, bank_name, account_number_masked, ifsc_code, upi_id, verification_status::TEXT " +
                    "FROM public.driver_bank_accounts WHERE driver_id = ?",
                    (rs, i) -> new MaskedBankAccountDto(
                            rs.getString("account_holder_name"),
                            rs.getString("bank_name"),
                            rs.getString("account_number_masked"),
                            rs.getString("ifsc_code"),
                            maskUpi(rs.getString("upi_id")),
                            rs.getString("verification_status")
                    ),
                    driverId
            );
            bank = bankRows.isEmpty() ? null : bankRows.getFirst();
        }
        List<DriverDocumentDto> docs = jdbc.query(
                "SELECT dd.id, dd.driver_id, p.full_name AS driver_name, dd.document_type::TEXT, dd.storage_bucket, " +
                "dd.storage_path, dd.mime_type, dd.file_size_bytes, dd.verification_status::TEXT, dd.rejection_reason, " +
                "dd.reviewed_at, dd.created_at FROM public.driver_documents dd " +
                "JOIN public.driver_profiles d ON d.id = dd.driver_id JOIN public.profiles p ON p.id = d.user_id " +
                "WHERE dd.driver_id = ? ORDER BY dd.created_at DESC",
                (rs, i) -> new DriverDocumentDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getString("driver_name"),
                        rs.getString("document_type"),
                        rs.getString("storage_bucket"),
                        rs.getString("storage_path"),
                        rs.getString("mime_type"),
                        rs.getLong("file_size_bytes"),
                        rs.getString("verification_status"),
                        rs.getString("rejection_reason"),
                        toInstant(rs.getTimestamp("reviewed_at")),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                driverId
        );
        List<VehicleSummaryDto> vehicles = jdbc.query(
                "SELECT v.id, v.driver_id, p.full_name AS driver_name, v.category_id, vc.display_name AS category_name, " +
                "v.registration_number, v.make, v.model, v.payload_capacity_kg, v.compliance_status::TEXT, " +
                "v.compliance_reviewed_at, v.compliance_reviewed_by, v.compliance_rejection_reason, " +
                "v.is_available, v.is_active, v.created_at FROM public.vehicles v " +
                "JOIN public.driver_profiles d ON d.id = v.driver_id JOIN public.profiles p ON p.id = d.user_id " +
                "JOIN public.vehicle_categories vc ON vc.id = v.category_id WHERE v.driver_id = ?",
                (rs, i) -> new VehicleSummaryDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getString("driver_name"),
                        rs.getObject("category_id", UUID.class),
                        rs.getString("category_name"),
                        rs.getString("registration_number"),
                        rs.getString("make"),
                        rs.getString("model"),
                        rs.getBigDecimal("payload_capacity_kg"),
                        rs.getString("compliance_status"),
                        toInstant(rs.getTimestamp("compliance_reviewed_at")),
                        rs.getObject("compliance_reviewed_by", UUID.class),
                        rs.getString("compliance_rejection_reason"),
                        rs.getBoolean("is_available"),
                        rs.getBoolean("is_active"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                driverId
        );
        List<BookingSummaryDto> deliveries = jdbc.query(
                bookingSelectSql("WHERE b.driver_id = ?") + " ORDER BY b.created_at DESC LIMIT 20",
                this::mapBookingSummary,
                driverId
        );
        List<AgentReviewDto> reviews = jdbc.query(
                "SELECT r.id, r.booking_id, b.booking_number, p.full_name AS customer_name, r.rating, r.comment, r.created_at " +
                "FROM public.reviews r JOIN public.bookings b ON b.id = r.booking_id " +
                "JOIN public.customer_profiles cp ON cp.id = r.customer_id JOIN public.profiles p ON p.id = cp.user_id " +
                "WHERE r.driver_id = ? ORDER BY r.created_at DESC LIMIT 20",
                (rs, i) -> new AgentReviewDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("booking_number"),
                        rs.getString("customer_name"),
                        rs.getShort("rating"),
                        rs.getString("comment"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                driverId
        );
        return new AdminAgentDetailDto(rows.getFirst(), bank, docs, vehicles, deliveries, reviews);
    }

    @Override
    @Transactional
    public void updateAgentAvailability(UUID driverId, String availabilityStatus, String reason, UUID adminUserId) {
        String normalized = availabilityStatus.trim().toUpperCase(Locale.ROOT);
        int updated = jdbc.update(
                "UPDATE public.driver_profiles SET availability_status = ?::public.driver_availability WHERE id = ?",
                normalized, driverId
        );
        if (updated == 0) {
            throw new ResourceNotFoundException("Agent not found: " + driverId);
        }
        recordAudit(adminUserId, "UPDATE_AGENT_AVAILABILITY", "DRIVER", driverId, reason,
                Map.of("newAvailability", normalized));
    }

    // ── D. Live Tracking ──────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<LiveTrackingItemDto> getLiveTracking(String search, String status) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(
                " WHERE b.status IN ('DRIVER_ASSIGNED','DRIVER_ARRIVED_PICKUP','LOADING','IN_TRANSIT','ARRIVED_DROP') "
        );
        if (hasText(status)) {
            where.append(" AND b.status::TEXT = ? ");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (hasText(search)) {
            String pat = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(b.booking_number) LIKE ? OR LOWER(COALESCE(dp_p.full_name,'')) LIKE ? OR LOWER(cp_p.full_name) LIKE ?) ");
            params.add(pat);
            params.add(pat);
            params.add(pat);
        }
        Instant staleCutoff = Instant.now().minus(STALE_LOCATION_MINUTES, ChronoUnit.MINUTES);
        return jdbc.query(
                "SELECT b.id AS booking_id, b.booking_number, b.status::TEXT AS booking_status, " +
                "b.driver_id, dp_p.full_name AS agent_name, dp_p.phone AS agent_phone, dp.availability_status::TEXT, " +
                "cp_p.full_name AS customer_name, b.estimated_duration_min, b.estimated_distance_km, " +
                "pk.address_line AS pickup_address, pk.latitude AS pickup_lat, pk.longitude AS pickup_lng, " +
                "dr.address_line AS drop_address, dr.latitude AS drop_lat, dr.longitude AS drop_lng, " +
                "loc.latitude AS cur_lat, loc.longitude AS cur_lng, loc.speed_kmph, loc.recorded_at " +
                "FROM public.bookings b " +
                "JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                "JOIN public.profiles cp_p ON cp_p.id = cp.user_id " +
                "LEFT JOIN public.driver_profiles dp ON dp.id = b.driver_id " +
                "LEFT JOIN public.profiles dp_p ON dp_p.id = dp.user_id " +
                "LEFT JOIN LATERAL (SELECT s.address_line, s.latitude, s.longitude FROM public.booking_stops s WHERE s.booking_id = b.id AND s.stop_type = 'PICKUP' ORDER BY s.sequence_order ASC LIMIT 1) pk ON TRUE " +
                "LEFT JOIN LATERAL (SELECT s.address_line, s.latitude, s.longitude FROM public.booking_stops s WHERE s.booking_id = b.id AND s.stop_type = 'DROP' ORDER BY s.sequence_order DESC LIMIT 1) dr ON TRUE " +
                "LEFT JOIN LATERAL (SELECT tl.latitude, tl.longitude, tl.speed_kmph, tl.recorded_at FROM public.trip_locations tl WHERE tl.booking_id = b.id ORDER BY tl.recorded_at DESC LIMIT 1) loc ON TRUE " +
                where + " ORDER BY loc.recorded_at DESC NULLS LAST, b.created_at DESC LIMIT 100",
                (rs, i) -> {
                    Instant recordedAt = toInstant(rs.getTimestamp("recorded_at"));
                    boolean stale = recordedAt == null || recordedAt.isBefore(staleCutoff);
                    return new LiveTrackingItemDto(
                            rs.getObject("booking_id", UUID.class),
                            rs.getString("booking_number"),
                            rs.getString("booking_status"),
                            rs.getObject("driver_id", UUID.class),
                            rs.getString("agent_name"),
                            maskPhone(rs.getString("agent_phone")),
                            rs.getString("availability_status"),
                            rs.getString("customer_name"),
                            rs.getString("pickup_address"),
                            getNullableDouble(rs, "pickup_lat"),
                            getNullableDouble(rs, "pickup_lng"),
                            rs.getString("drop_address"),
                            getNullableDouble(rs, "drop_lat"),
                            getNullableDouble(rs, "drop_lng"),
                            getNullableDouble(rs, "cur_lat"),
                            getNullableDouble(rs, "cur_lng"),
                            rs.getBigDecimal("speed_kmph"),
                            (Integer) rs.getObject("estimated_duration_min"),
                            rs.getBigDecimal("estimated_distance_km"),
                            recordedAt,
                            stale
                    );
                },
                params.toArray()
        );
    }

    // ── E. Booking Operations ─────────────────────────────────────────────────

    @Override
    @Transactional
    public void assignAgentToBooking(UUID bookingId, AssignAgentRequest request, UUID adminUserId) {
        List<Map<String, Object>> bookingRows = jdbc.queryForList(
                "SELECT b.status::TEXT AS status, b.booking_number, cp.user_id AS customer_user_id " +
                "FROM public.bookings b " +
                "JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                "WHERE b.id = ? FOR UPDATE OF b",
                bookingId
        );
        if (bookingRows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        Map<String, Object> bookingRow = bookingRows.getFirst();
        String currentStatus = String.valueOf(bookingRow.get("status"));
        String bookingNumber = String.valueOf(bookingRow.get("booking_number"));
        UUID customerUserId = (UUID) bookingRow.get("customer_user_id");
        if (TERMINAL_BOOKING_STATUSES.contains(currentStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_BOOKING_STATE",
                    "Cannot assign or reassign agent for booking in terminal status: " + currentStatus);
        }
        List<Map<String, Object>> driverRows = jdbc.queryForList(
                "SELECT kyc_status::TEXT AS kyc_status, user_id FROM public.driver_profiles WHERE id = ? AND is_active = TRUE FOR UPDATE",
                request.driverId()
        );
        if (driverRows.isEmpty()) {
            throw new ResourceNotFoundException("Active agent not found: " + request.driverId());
        }
        if (!"APPROVED".equals(String.valueOf(driverRows.getFirst().get("kyc_status")))) {
            throw new ApiException(HttpStatus.CONFLICT, "AGENT_KYC_NOT_APPROVED",
                    "Only KYC-approved agents can be assigned to deliveries.");
        }
        UUID driverUserId = (UUID) driverRows.getFirst().get("user_id");
        String nextStatus = Set.of("DRAFT", "REQUESTED", "SEARCHING_DRIVER").contains(currentStatus)
                ? "DRIVER_ASSIGNED" : currentStatus;
        jdbc.update(
                "UPDATE public.driver_assignments SET assignment_status = 'EXPIRED', responded_at = COALESCE(responded_at, NOW()) " +
                "WHERE booking_id = ? AND assignment_status = 'OFFERED'",
                bookingId
        );
        jdbc.update(
                "UPDATE public.bookings SET driver_id = ?, vehicle_id = COALESCE(?, vehicle_id), status = ?::public.booking_status WHERE id = ?",
                request.driverId(), request.vehicleId(), nextStatus, bookingId
        );
        jdbc.update(
                "INSERT INTO public.driver_assignments (booking_id, driver_id, vehicle_id, assignment_status, notes) VALUES (?, ?, ?, 'ACCEPTED', ?)",
                bookingId, request.driverId(), request.vehicleId(), request.notes()
        );
        jdbc.update(
                "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                "VALUES (?, ?::public.booking_status, ?::public.booking_status, ?, ?)",
                bookingId, currentStatus, nextStatus, adminUserId,
                hasText(request.notes()) ? request.notes() : "Agent assigned by Super Admin"
        );
        if (customerUserId != null) {
            jdbc.update(
                    "INSERT INTO public.notifications (recipient_id, booking_id, channel, category, title, body) " +
                    "VALUES (?, ?, 'IN_APP', 'BOOKING', ?, ?)",
                    customerUserId, bookingId,
                    "Delivery Partner Assigned — " + bookingNumber,
                    "A verified Parcel Mithra delivery partner has been assigned to booking " + bookingNumber + "."
            );
        }
        if (driverUserId != null) {
            jdbc.update(
                    "INSERT INTO public.notifications (recipient_id, booking_id, channel, category, title, body) " +
                    "VALUES (?, ?, 'IN_APP', 'BOOKING', ?, ?)",
                    driverUserId, bookingId,
                    "New Assigned Delivery — " + bookingNumber,
                    "Operations assigned booking " + bookingNumber + " to you. Open Active Trip to proceed."
            );
        }
        recordAudit(adminUserId, "ASSIGN_AGENT", "BOOKING", bookingId,
                hasText(request.notes()) ? request.notes() : "Assigned agent via Control Centre",
                Map.of("driverId", request.driverId().toString(), "fromStatus", currentStatus, "toStatus", nextStatus));
    }

    @Override
    @Transactional
    public void cancelBookingAsAdmin(UUID bookingId, String reason, UUID adminUserId) {
        List<Map<String, Object>> bookingRows = jdbc.queryForList(
                "SELECT b.status::TEXT AS status, b.booking_number, b.driver_id, cp.user_id AS customer_user_id " +
                "FROM public.bookings b " +
                "JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                "WHERE b.id = ? FOR UPDATE OF b",
                bookingId
        );
        if (bookingRows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        Map<String, Object> bookingRow = bookingRows.getFirst();
        String currentStatus = String.valueOf(bookingRow.get("status"));
        String bookingNumber = String.valueOf(bookingRow.get("booking_number"));
        UUID customerUserId = (UUID) bookingRow.get("customer_user_id");
        UUID driverId = (UUID) bookingRow.get("driver_id");
        if (TERMINAL_BOOKING_STATUSES.contains(currentStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_BOOKING_STATE",
                    "Booking cannot be cancelled from status: " + currentStatus);
        }
        jdbc.update(
                "UPDATE public.bookings SET status = 'CANCELLED_BY_ADMIN'::public.booking_status, " +
                "cancelled_at = NOW(), cancellation_reason = ? WHERE id = ?",
                reason.trim(), bookingId
        );
        jdbc.update(
                "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                "VALUES (?, ?::public.booking_status, 'CANCELLED_BY_ADMIN'::public.booking_status, ?, ?)",
                bookingId, currentStatus, adminUserId, reason.trim()
        );
        if (customerUserId != null) {
            jdbc.update(
                    "INSERT INTO public.notifications (recipient_id, booking_id, channel, category, title, body) " +
                    "VALUES (?, ?, 'IN_APP', 'BOOKING', ?, ?)",
                    customerUserId, bookingId,
                    "Booking Cancelled — " + bookingNumber,
                    "Booking " + bookingNumber + " was cancelled by operations: " + reason.trim()
            );
        }
        if (driverId != null) {
            List<UUID> driverUserIds = jdbc.query(
                    "SELECT user_id FROM public.driver_profiles WHERE id = ?",
                    (rs, i) -> rs.getObject(1, UUID.class),
                    driverId
            );
            if (!driverUserIds.isEmpty() && driverUserIds.getFirst() != null) {
                jdbc.update(
                        "INSERT INTO public.notifications (recipient_id, booking_id, channel, category, title, body) " +
                        "VALUES (?, ?, 'IN_APP', 'BOOKING', ?, ?)",
                        driverUserIds.getFirst(), bookingId,
                        "Trip Cancelled — " + bookingNumber,
                        "Booking " + bookingNumber + " was cancelled by operations: " + reason.trim()
                );
            }
        }
        recordAudit(adminUserId, "ADMIN_CANCEL_BOOKING", "BOOKING", bookingId, reason.trim(),
                Map.of("fromStatus", currentStatus, "toStatus", "CANCELLED_BY_ADMIN"));
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                new com.logistics.platform.events.OperationalEventRequest(
                        "booking:cancelled:admin:" + bookingId,
                        "BOOKING_CANCELLED_BY_ADMIN",
                        com.logistics.platform.events.AdminEventCategory.BOOKINGS,
                        "WARNING",
                        adminUserId,
                        "SUPER_ADMIN",
                        bookingId,
                        "BOOKING",
                        bookingId,
                        "Booking Cancelled by Admin — " + bookingNumber,
                        "Reason: " + reason.trim(),
                        "/super-admin/bookings",
                        Map.of("bookingNumber", bookingNumber, "fromStatus", currentStatus)
                )
        );
    }

    @Override
    @Transactional(readOnly = true)
    public DeliveryVerificationDto getDeliveryVerification(UUID bookingId) {
        List<String> bookingNums = jdbc.query(
                "SELECT booking_number FROM public.bookings WHERE id = ?",
                (rs, i) -> rs.getString(1),
                bookingId
        );
        if (bookingNums.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        String bookingNumber = bookingNums.getFirst();
        boolean hasPickupCol = columnExists("bookings", "pickup_otp_verified_at");
        Instant pickupVerifiedAt = hasPickupCol
                ? jdbc.queryForObject("SELECT pickup_otp_verified_at FROM public.bookings WHERE id = ?",
                (rs, i) -> toInstant(rs.getTimestamp(1)), bookingId)
                : null;
        if (!tableExists("delivery_proofs")) {
            return new DeliveryVerificationDto(bookingId, bookingNumber, pickupVerifiedAt != null, pickupVerifiedAt,
                    null, null, false, false, false, BigDecimal.ZERO, null);
        }
        List<DeliveryVerificationDto> proofs = jdbc.query(
                "SELECT recipient_name, handover_reference, (photo_storage_path IS NOT NULL) AS has_photo, " +
                "(signature_storage_path IS NOT NULL) AS has_sig, cash_collected_confirmed, cash_collected_inr, delivered_at " +
                "FROM public.delivery_proofs WHERE booking_id = ?",
                (rs, i) -> new DeliveryVerificationDto(
                        bookingId, bookingNumber, pickupVerifiedAt != null, pickupVerifiedAt,
                        rs.getString("recipient_name"), rs.getString("handover_reference"),
                        rs.getBoolean("has_photo"), rs.getBoolean("has_sig"),
                        rs.getBoolean("cash_collected_confirmed"), rs.getBigDecimal("cash_collected_inr"),
                        toInstant(rs.getTimestamp("delivered_at"))
                ),
                bookingId
        );
        return proofs.isEmpty()
                ? new DeliveryVerificationDto(bookingId, bookingNumber, pickupVerifiedAt != null, pickupVerifiedAt,
                null, null, false, false, false, BigDecimal.ZERO, null)
                : proofs.getFirst();
    }

    // ── F. Payments & Refunds ─────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PaymentSummaryDto> listPayments(String search, String status, String method, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        if (hasText(search)) {
            String pat = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(b.booking_number) LIKE ? OR LOWER(COALESCE(pay.razorpay_order_id,'')) LIKE ? OR LOWER(COALESCE(pay.razorpay_payment_id,'')) LIKE ? OR LOWER(cp_p.full_name) LIKE ?) ");
            params.add(pat);
            params.add(pat);
            params.add(pat);
            params.add(pat);
        }
        if (hasText(status)) {
            where.append(" AND pay.status::TEXT = ? ");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (hasText(method)) {
            where.append(" AND pay.payment_method::TEXT = ? ");
            params.add(method.trim().toUpperCase(Locale.ROOT));
        }
        long total = countWithParams(
                "SELECT COUNT(*) FROM public.payments pay JOIN public.bookings b ON b.id = pay.booking_id " +
                "JOIN public.customer_profiles cp ON cp.id = pay.customer_id JOIN public.profiles cp_p ON cp_p.id = cp.user_id " + where,
                params
        );
        List<Object> qp = new ArrayList<>(params);
        qp.add(safeSize);
        qp.add(safePage * safeSize);
        List<PaymentSummaryDto> items = jdbc.query(
                paymentSelectSql(where.toString()) + " ORDER BY pay.created_at DESC LIMIT ? OFFSET ?",
                this::mapPaymentSummary,
                qp.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentDetailDto getPaymentDetail(UUID paymentId) {
        List<PaymentSummaryDto> rows = jdbc.query(
                paymentSelectSql("WHERE pay.id = ?"),
                this::mapPaymentSummary,
                paymentId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Payment not found: " + paymentId);
        }
        PaymentSummaryDto payment = rows.getFirst();
        List<RefundDto> refunds = jdbc.query(
                "SELECT r.id, r.payment_id, b.booking_number, r.razorpay_refund_id, r.amount_inr, r.status, r.reason, " +
                "r.initiated_by, r.processed_at, r.created_at FROM public.payment_refunds r " +
                "JOIN public.payments pay ON pay.id = r.payment_id JOIN public.bookings b ON b.id = pay.booking_id " +
                "WHERE r.payment_id = ? ORDER BY r.created_at DESC",
                this::mapRefund,
                paymentId
        );
        BigDecimal refunded = refunds.stream()
                .filter(r -> !"FAILED".equalsIgnoreCase(r.status()))
                .map(RefundDto::amountInr)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = payment.amountInr().subtract(refunded).max(BigDecimal.ZERO);
        return new PaymentDetailDto(payment, refunded, remaining, refunds);
    }

    @Override
    @Transactional
    public RefundDto initiateRefund(UUID paymentId, InitiateRefundRequest request, UUID adminUserId) {
        PaymentDetailDto detail = getPaymentDetail(paymentId);
        PaymentSummaryDto pay = detail.payment();
        if (!"CAPTURED".equals(pay.status()) || !pay.signatureVerified()) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_REFUNDABLE",
                    "Only CAPTURED payments with verified backend Razorpay signature can be refunded.");
        }
        if (request.amountInr().compareTo(detail.refundableRemainingInr()) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REFUND_EXCEEDS_BALANCE",
                    "Refund amount exceeds remaining refundable balance of INR " + detail.refundableRemainingInr());
        }
        UUID refundId = jdbc.queryForObject(
                "INSERT INTO public.payment_refunds (payment_id, amount_inr, status, reason, initiated_by) " +
                "VALUES (?, ?, 'INITIATED', ?, ?) RETURNING id",
                UUID.class, paymentId, request.amountInr(), request.reason().trim(), adminUserId
        );
        recordAudit(adminUserId, "INITIATE_REFUND", "PAYMENT", paymentId, request.reason().trim(),
                Map.of("refundId", String.valueOf(refundId), "amountInr", request.amountInr().toPlainString()));
        return jdbc.queryForObject(
                "SELECT r.id, r.payment_id, b.booking_number, r.razorpay_refund_id, r.amount_inr, r.status, r.reason, " +
                "r.initiated_by, r.processed_at, r.created_at FROM public.payment_refunds r " +
                "JOIN public.payments pay ON pay.id = r.payment_id JOIN public.bookings b ON b.id = pay.booking_id WHERE r.id = ?",
                this::mapRefund, refundId
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RefundDto> listRefunds(String status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        String where = hasText(status) ? " WHERE r.status = ? " : "";
        if (hasText(status)) params.add(status.trim().toUpperCase(Locale.ROOT));
        long total = countWithParams("SELECT COUNT(*) FROM public.payment_refunds r " + where, params);
        List<Object> qp = new ArrayList<>(params);
        qp.add(safeSize);
        qp.add(safePage * safeSize);
        List<RefundDto> items = jdbc.query(
                "SELECT r.id, r.payment_id, b.booking_number, r.razorpay_refund_id, r.amount_inr, r.status, r.reason, " +
                "r.initiated_by, r.processed_at, r.created_at FROM public.payment_refunds r " +
                "JOIN public.payments pay ON pay.id = r.payment_id JOIN public.bookings b ON b.id = pay.booking_id " +
                where + " ORDER BY r.created_at DESC LIMIT ? OFFSET ?",
                this::mapRefund, qp.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public String exportPaymentsCsv(String status, String method) {
        PageResponse<PaymentSummaryDto> page = listPayments(null, status, method, 0, MAX_PAGE_SIZE);
        StringBuilder sb = new StringBuilder("Payment ID,Booking Number,Customer,Amount INR,Method,Status,Razorpay Order ID,Razorpay Payment ID,Signature Verified,Created At\n");
        for (PaymentSummaryDto p : page.items()) {
            sb.append(csv(p.id())).append(',')
              .append(csv(p.bookingNumber())).append(',')
              .append(csv(p.customerName())).append(',')
              .append(csv(p.amountInr())).append(',')
              .append(csv(p.paymentMethod())).append(',')
              .append(csv(p.status())).append(',')
              .append(csv(p.razorpayOrderId())).append(',')
              .append(csv(p.razorpayPaymentId())).append(',')
              .append(csv(p.signatureVerified())).append(',')
              .append(csv(p.createdAt())).append('\n');
        }
        return sb.toString();
    }

    // ── G. Pricing & Fare Management ──────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<PricingRuleDto> listPricingRules(String categoryCode, Boolean activeOnly) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        if (hasText(categoryCode)) {
            TwoWheelerCategory validated = TwoWheelerCategory.requireAllowed(categoryCode);
            where.append(" AND vc.code = ? ");
            params.add(validated.name());
        }
        if (Boolean.TRUE.equals(activeOnly)) {
            where.append(" AND pr.is_active = TRUE ");
        }
        return jdbc.query(
                "SELECT pr.id, pr.service_zone_id, sz.name AS zone_name, pr.vehicle_category_id, vc.code, vc.display_name, " +
                "vc.max_payload_kg, pr.base_fare_inr, pr.base_distance_km, pr.per_km_rate_inr, pr.per_min_waiting_inr, " +
                "pr.minimum_fare_inr, pr.surge_multiplier_cap, pr.platform_commission_pct, pr.tax_pct, " +
                "pr.effective_from, pr.effective_to, pr.is_active, pr.updated_at " +
                "FROM public.pricing_rules pr " +
                "JOIN public.vehicle_categories vc ON vc.id = pr.vehicle_category_id " +
                "LEFT JOIN public.service_zones sz ON sz.id = pr.service_zone_id " +
                where + " ORDER BY vc.code, pr.effective_from DESC",
                this::mapPricingRule,
                params.toArray()
        );
    }

    @Override
    @Transactional
    public PricingRuleDto createPricingRule(UpsertPricingRuleRequest request, UUID adminUserId) {
        TwoWheelerCategory category = TwoWheelerCategory.requireAllowed(request.categoryCode());
        UUID categoryId = resolveCategoryId(category.name());
        Instant effFrom = request.effectiveFrom() != null ? request.effectiveFrom() : Instant.now();
        if (request.effectiveTo() != null && !request.effectiveTo().isAfter(effFrom)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EFFECTIVE_WINDOW",
                    "effectiveTo must be after effectiveFrom.");
        }
        UUID id = jdbc.queryForObject(
                "INSERT INTO public.pricing_rules (service_zone_id, vehicle_category_id, base_fare_inr, base_distance_km, " +
                "per_km_rate_inr, per_min_waiting_inr, minimum_fare_inr, surge_multiplier_cap, platform_commission_pct, " +
                "tax_pct, effective_from, effective_to, is_active) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                UUID.class, request.serviceZoneId(), categoryId, request.baseFareInr(), request.baseDistanceKm(),
                request.perKmRateInr(), request.perMinWaitingInr(), request.minimumFareInr(), request.surgeMultiplierCap(),
                request.platformCommissionPct(), request.taxPct(), Timestamp.from(effFrom),
                request.effectiveTo() != null ? Timestamp.from(request.effectiveTo()) : null, request.active()
        );
        recordAudit(adminUserId, "CREATE_PRICING_RULE", "PRICING_RULE", id, request.reason().trim(),
                Map.of("categoryCode", category.name(), "baseFareInr", request.baseFareInr().toPlainString()));
        return fetchPricingRule(id);
    }

    @Override
    @Transactional
    public PricingRuleDto updatePricingRule(UUID id, UpsertPricingRuleRequest request, UUID adminUserId) {
        TwoWheelerCategory category = TwoWheelerCategory.requireAllowed(request.categoryCode());
        UUID categoryId = resolveCategoryId(category.name());
        int updated = jdbc.update(
                "UPDATE public.pricing_rules SET service_zone_id = ?, vehicle_category_id = ?, base_fare_inr = ?, " +
                "base_distance_km = ?, per_km_rate_inr = ?, per_min_waiting_inr = ?, minimum_fare_inr = ?, " +
                "surge_multiplier_cap = ?, platform_commission_pct = ?, tax_pct = ?, effective_from = COALESCE(?, effective_from), " +
                "effective_to = ?, is_active = ? WHERE id = ?",
                request.serviceZoneId(), categoryId, request.baseFareInr(), request.baseDistanceKm(),
                request.perKmRateInr(), request.perMinWaitingInr(), request.minimumFareInr(), request.surgeMultiplierCap(),
                request.platformCommissionPct(), request.taxPct(),
                request.effectiveFrom() != null ? Timestamp.from(request.effectiveFrom()) : null,
                request.effectiveTo() != null ? Timestamp.from(request.effectiveTo()) : null,
                request.active(), id
        );
        if (updated == 0) {
            throw new ResourceNotFoundException("Pricing rule not found: " + id);
        }
        recordAudit(adminUserId, "UPDATE_PRICING_RULE", "PRICING_RULE", id, request.reason().trim(),
                Map.of("categoryCode", category.name(), "baseFareInr", request.baseFareInr().toPlainString()));
        return fetchPricingRule(id);
    }

    @Override
    @Transactional
    public PricingRuleDto setPricingRuleActive(UUID id, boolean active, String reason, UUID adminUserId) {
        int updated = jdbc.update("UPDATE public.pricing_rules SET is_active = ? WHERE id = ?", active, id);
        if (updated == 0) {
            throw new ResourceNotFoundException("Pricing rule not found: " + id);
        }
        recordAudit(adminUserId, "TOGGLE_PRICING_RULE", "PRICING_RULE", id, reason.trim(), Map.of("active", active));
        return fetchPricingRule(id);
    }

    // ── H. Agent Earnings & Payouts ───────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public PayoutSummaryDto getPayoutSummary() {
        BigDecimal gross = decimal("SELECT COALESCE(SUM(amount_inr), 0) FROM public.driver_earnings WHERE entry_type IN ('TRIP_PAYOUT','BONUS','ADJUSTMENT')");
        BigDecimal pending = decimal("SELECT COALESCE(SUM(amount_inr), 0) FROM public.driver_earnings WHERE entry_type IN ('TRIP_PAYOUT','BONUS','ADJUSTMENT') AND settled_at IS NULL");
        BigDecimal commission = decimal("SELECT COALESCE(SUM(ABS(amount_inr)), 0) FROM public.driver_earnings WHERE entry_type = 'PLATFORM_COMMISSION'");
        BigDecimal completed = tableExists("driver_payouts")
                ? decimal("SELECT COALESCE(SUM(amount_inr), 0) FROM public.driver_payouts WHERE status = 'PROCESSED'")
                : BigDecimal.ZERO;
        BigDecimal eligible = pending.subtract(commission).max(BigDecimal.ZERO);
        return new PayoutSummaryDto(gross, pending, eligible, completed, commission, false);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AgentEarningSummaryDto> listAgentEarnings(String search, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        String where = "";
        if (hasText(search)) {
            String pat = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            where = " WHERE LOWER(p.full_name) LIKE ? OR COALESCE(p.phone,'') LIKE ? ";
            params.add(pat);
            params.add(pat);
        }
        long total = countWithParams("SELECT COUNT(*) FROM public.driver_profiles d JOIN public.profiles p ON p.id = d.user_id " + where, params);
        List<Object> qp = new ArrayList<>(params);
        qp.add(safeSize);
        qp.add(safePage * safeSize);
        boolean hasBank = tableExists("driver_bank_accounts");
        String bankExpr = hasBank
                ? "(SELECT ba.verification_status::TEXT FROM public.driver_bank_accounts ba WHERE ba.driver_id = d.id LIMIT 1)"
                : "'NOT_SUBMITTED'";
        List<AgentEarningSummaryDto> items = jdbc.query(
                "SELECT d.id, p.full_name, p.phone, d.completed_trips_count, " +
                "(SELECT COALESCE(SUM(e.amount_inr),0) FROM public.driver_earnings e WHERE e.driver_id = d.id AND e.entry_type IN ('TRIP_PAYOUT','BONUS','ADJUSTMENT')) AS gross, " +
                "(SELECT COALESCE(SUM(ABS(e.amount_inr)),0) FROM public.driver_earnings e WHERE e.driver_id = d.id AND e.entry_type = 'PLATFORM_COMMISSION') AS comm, " +
                "(SELECT COALESCE(SUM(e.amount_inr),0) FROM public.driver_earnings e WHERE e.driver_id = d.id AND e.entry_type IN ('TRIP_PAYOUT','BONUS','ADJUSTMENT') AND e.settled_at IS NOT NULL) AS settled, " +
                "(SELECT COALESCE(SUM(e.amount_inr),0) FROM public.driver_earnings e WHERE e.driver_id = d.id AND e.entry_type IN ('TRIP_PAYOUT','BONUS','ADJUSTMENT') AND e.settled_at IS NULL) AS pending, " +
                bankExpr + " AS bank_status FROM public.driver_profiles d JOIN public.profiles p ON p.id = d.user_id " + where +
                " ORDER BY gross DESC LIMIT ? OFFSET ?",
                (rs, i) -> new AgentEarningSummaryDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("full_name"),
                        maskPhone(rs.getString("phone")),
                        rs.getLong("completed_trips_count"),
                        rs.getBigDecimal("gross"),
                        rs.getBigDecimal("comm"),
                        rs.getBigDecimal("settled"),
                        rs.getBigDecimal("pending"),
                        rs.getString("bank_status")
                ),
                qp.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AgentPayoutDto> listPayouts(String status, int page, int size) {
        if (!tableExists("driver_payouts")) {
            return buildPage(List.of(), Math.max(0, page), clampSize(size), 0L);
        }
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        String where = hasText(status) ? " WHERE dp_out.status = ? " : "";
        if (hasText(status)) params.add(status.trim().toUpperCase(Locale.ROOT));
        long total = countWithParams("SELECT COUNT(*) FROM public.driver_payouts dp_out " + where, params);
        List<Object> qp = new ArrayList<>(params);
        qp.add(safeSize);
        qp.add(safePage * safeSize);
        List<AgentPayoutDto> items = jdbc.query(
                "SELECT dp_out.id, dp_out.driver_id, p.full_name AS agent_name, dp_out.reference_number, " +
                "dp_out.amount_inr, dp_out.currency, dp_out.bank_account_masked, dp_out.ifsc_code, dp_out.status, " +
                "dp_out.initiated_at, dp_out.settled_at, dp_out.created_at FROM public.driver_payouts dp_out " +
                "JOIN public.driver_profiles d ON d.id = dp_out.driver_id JOIN public.profiles p ON p.id = d.user_id " +
                where + " ORDER BY dp_out.created_at DESC LIMIT ? OFFSET ?",
                (rs, i) -> new AgentPayoutDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getString("agent_name"),
                        rs.getString("reference_number"),
                        rs.getBigDecimal("amount_inr"),
                        rs.getString("currency"),
                        rs.getString("bank_account_masked"),
                        rs.getString("ifsc_code"),
                        rs.getString("status"),
                        toInstant(rs.getTimestamp("initiated_at")),
                        toInstant(rs.getTimestamp("settled_at")),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                qp.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    // ── I. Support & Disputes ─────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public SupportTicketDetailDto getSupportTicketDetail(UUID ticketId) {
        List<SupportTicketDetailDto> rows = jdbc.query(
                "SELECT t.id, t.ticket_number, t.requester_id, p.full_name AS requester_name, p.phone AS requester_phone, " +
                "CASE WHEN EXISTS (SELECT 1 FROM public.user_roles ur WHERE ur.user_id=t.requester_id AND ur.role='DRIVER') THEN 'DRIVER' " +
                "WHEN EXISTS (SELECT 1 FROM public.user_roles ur WHERE ur.user_id=t.requester_id AND ur.role='CUSTOMER') THEN 'CUSTOMER' ELSE 'UNKNOWN' END AS requester_role, " +
                "t.booking_id, b.booking_number, t.category, t.subject, t.description, t.priority::TEXT, " +
                "CASE WHEN t.status::TEXT='WAITING_USER' THEN 'WAITING_FOR_USER' ELSE t.status::TEXT END AS status, t.assigned_to, " +
                "ap.full_name AS assigned_name, t.resolution_notes, t.resolved_at, t.created_at " +
                "FROM public.support_tickets t JOIN public.profiles p ON p.id = t.requester_id " +
                "LEFT JOIN public.bookings b ON b.id=t.booking_id " +
                "LEFT JOIN public.profiles ap ON ap.id = t.assigned_to WHERE t.id = ?",
                (rs, i) -> new SupportTicketDetailDto(
                        new SupportTicketDto(
                                rs.getObject("id", UUID.class), rs.getString("ticket_number"),
                                rs.getObject("requester_id", UUID.class), rs.getString("requester_name"),
                                "DRIVER".equals(rs.getString("requester_role")) ? "DRIVER" : "CUSTOMER".equals(rs.getString("requester_role")) ? "CUSTOMER" : "UNKNOWN",
                                maskPhone(rs.getString("requester_phone")),
                                rs.getObject("booking_id", UUID.class), rs.getString("booking_number"), rs.getString("category"),
                                rs.getString("subject"), rs.getString("priority"), rs.getString("status"),
                                toInstant(rs.getTimestamp("created_at"))
                        ),
                        rs.getString("description"),
                        rs.getObject("assigned_to", UUID.class),
                        rs.getString("assigned_name"),
                        rs.getString("resolution_notes"),
                        toInstant(rs.getTimestamp("resolved_at")),
                        List.of()
                ),
                ticketId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Support ticket not found: " + ticketId);
        }
        List<SupportMessageDto> messages = jdbc.query(
                "SELECT m.id, m.ticket_id, m.sender_id, p.full_name AS sender_name, m.message_body, m.is_internal, m.created_at " +
                "FROM public.support_messages m JOIN public.profiles p ON p.id = m.sender_id " +
                "WHERE m.ticket_id = ? ORDER BY m.created_at ASC",
                (rs, i) -> new SupportMessageDto(
                        rs.getObject("id", UUID.class), rs.getObject("ticket_id", UUID.class),
                        rs.getObject("sender_id", UUID.class), rs.getString("sender_name"),
                        rs.getString("message_body"), rs.getBoolean("is_internal"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                ticketId
        );
        SupportTicketDetailDto base = rows.getFirst();
        return new SupportTicketDetailDto(base.ticket(), base.description(), base.assignedTo(),
                base.assignedToName(), base.resolutionNotes(), base.resolvedAt(), messages);
    }

    @Override
    @Transactional
    public void updateSupportTicket(UUID ticketId, UpdateSupportTicketRequest request, UUID adminUserId) {
        String requestedStatus = request.status() == null ? null : "WAITING_FOR_USER".equals(request.status()) ? "WAITING_USER" : request.status();
        String resolvedExpr = requestedStatus != null && Set.of("RESOLVED", "CLOSED").contains(requestedStatus)
                ? "COALESCE(resolved_at, NOW())"
                : requestedStatus != null && Set.of("OPEN", "IN_PROGRESS", "WAITING_USER").contains(requestedStatus)
                        ? "NULL" : "resolved_at";
        int updated = jdbc.update(
                "UPDATE public.support_tickets SET " +
                "status = COALESCE(?::public.ticket_status, status), " +
                "priority = COALESCE(?::public.ticket_priority, priority), " +
                "assigned_to = COALESCE(?, assigned_to), " +
                "resolution_notes = COALESCE(?, resolution_notes), " +
                "resolved_at = " + resolvedExpr + " WHERE id = ?",
                requestedStatus, request.priority(), request.assignedTo(), request.resolutionNotes(), ticketId
        );
        if (updated == 0) {
            throw new ResourceNotFoundException("Support ticket not found: " + ticketId);
        }
        recordAudit(adminUserId, "UPDATE_SUPPORT_TICKET", "SUPPORT_TICKET", ticketId,
                hasText(request.resolutionNotes()) ? request.resolutionNotes() : "Updated support ticket",
                Map.of("status", String.valueOf(request.status()), "priority", String.valueOf(request.priority())));
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "support:updated:" + ticketId + ":" + System.currentTimeMillis(),
                        "SUPPORT_TICKET_UPDATED",
                        com.logistics.platform.events.AdminEventCategory.SUPPORT,
                        adminUserId,
                        "SUPER_ADMIN",
                        null,
                        "SUPPORT_TICKET",
                        ticketId,
                        "Support Ticket Updated",
                        "Ticket " + ticketId + " updated (status: " + String.valueOf(request.status()) + ", priority: " + String.valueOf(request.priority()) + ").",
                        "/super-admin/support",
                        Map.of("ticketId", ticketId.toString())
                )
        );
    }

    @Override
    @Transactional
    public void addSupportMessage(UUID ticketId, AddSupportMessageRequest request, UUID adminUserId) {
        long exists = countWithParams("SELECT COUNT(*) FROM public.support_tickets WHERE id = ?", List.of(ticketId));
        if (exists == 0) {
            throw new ResourceNotFoundException("Support ticket not found: " + ticketId);
        }
        jdbc.update(
                "INSERT INTO public.support_messages (ticket_id, sender_id, message_body, is_internal) VALUES (?, ?, ?, ?)",
                ticketId, adminUserId, request.messageBody().trim(), request.internal()
        );
        recordAudit(adminUserId, request.internal() ? "ADD_SUPPORT_INTERNAL_NOTE" : "REPLY_SUPPORT_TICKET",
                "SUPPORT_TICKET", ticketId, request.internal() ? "Internal support note added" : "Admin reply added",
                Map.of("internal", request.internal()));
    }

    @Override
    @Transactional(readOnly = true)
    public DisputeDetailDto getDisputeDetail(UUID disputeId) {
        List<DisputeDetailDto> rows = jdbc.query(
                "SELECT d.id, d.booking_id, b.booking_number, d.payment_id, d.raised_by, d.assigned_to, " +
                "ap.full_name AS assigned_name, d.reason_code, d.status, d.description, d.resolution_notes, " +
                "d.resolved_at, d.created_at FROM public.disputes d " +
                "JOIN public.bookings b ON b.id = d.booking_id " +
                "LEFT JOIN public.profiles ap ON ap.id = d.assigned_to WHERE d.id = ?",
                (rs, i) -> new DisputeDetailDto(
                        new DisputeDto(
                                rs.getObject("id", UUID.class), rs.getObject("booking_id", UUID.class),
                                rs.getString("booking_number"), rs.getObject("raised_by", UUID.class),
                                rs.getString("reason_code"), rs.getString("status"),
                                rs.getString("description"), toInstant(rs.getTimestamp("created_at"))
                        ),
                        rs.getObject("payment_id", UUID.class), rs.getObject("assigned_to", UUID.class),
                        rs.getString("assigned_name"), rs.getString("resolution_notes"),
                        toInstant(rs.getTimestamp("resolved_at")), List.of(), List.of()
                ),
                disputeId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Dispute not found: " + disputeId);
        }
        List<DisputeEvidenceDto> evidence = tableExists("dispute_evidence")
                ? jdbc.query("SELECT id, storage_bucket, storage_path, mime_type, file_size_bytes, description, created_at FROM public.dispute_evidence WHERE dispute_id = ? ORDER BY created_at DESC",
                (rs, i) -> new DisputeEvidenceDto(rs.getObject("id", UUID.class), rs.getString("storage_bucket"),
                        rs.getString("storage_path"), rs.getString("mime_type"), rs.getLong("file_size_bytes"),
                        rs.getString("description"), toInstant(rs.getTimestamp("created_at"))), disputeId)
                : List.of();
        List<DisputeHistoryDto> history = tableExists("dispute_status_history")
                ? jdbc.query("SELECT id, from_status, to_status, changed_by, internal_note, created_at FROM public.dispute_status_history WHERE dispute_id = ? ORDER BY created_at DESC",
                (rs, i) -> new DisputeHistoryDto(rs.getObject("id", UUID.class), rs.getString("from_status"),
                        rs.getString("to_status"), rs.getObject("changed_by", UUID.class),
                        rs.getString("internal_note"), toInstant(rs.getTimestamp("created_at"))), disputeId)
                : List.of();
        DisputeDetailDto base = rows.getFirst();
        return new DisputeDetailDto(base.dispute(), base.paymentId(), base.assignedTo(), base.assignedToName(),
                base.resolutionNotes(), base.resolvedAt(), evidence, history);
    }

    @Override
    @Transactional
    public void updateDispute(UUID disputeId, UpdateDisputeRequest request, UUID adminUserId) {
        List<String> prevStatuses = jdbc.query(
                "SELECT status FROM public.disputes WHERE id = ?",
                (rs, i) -> rs.getString(1),
                disputeId
        );
        if (prevStatuses.isEmpty()) {
            throw new ResourceNotFoundException("Dispute not found: " + disputeId);
        }
        String fromStatus = prevStatuses.getFirst();
        String toStatus = hasText(request.status()) ? request.status().trim().toUpperCase(Locale.ROOT) : fromStatus;
        String resolvedExpr = Set.of("RESOLVED_REFUND", "RESOLVED_NO_ACTION", "REJECTED").contains(toStatus)
                ? "COALESCE(resolved_at, NOW())" : "resolved_at";
        jdbc.update(
                "UPDATE public.disputes SET status = ?, assigned_to = COALESCE(?, assigned_to), " +
                "resolution_notes = COALESCE(?, resolution_notes), resolved_at = " + resolvedExpr + " WHERE id = ?",
                toStatus, request.assignedTo(), request.resolutionNotes(), disputeId
        );
        if (tableExists("dispute_status_history")) {
            jdbc.update(
                    "INSERT INTO public.dispute_status_history (dispute_id, from_status, to_status, changed_by, internal_note) VALUES (?, ?, ?, ?, ?)",
                    disputeId, fromStatus, toStatus, adminUserId,
                    hasText(request.internalNote()) ? request.internalNote() : request.resolutionNotes()
            );
        }
        recordAudit(adminUserId, "UPDATE_DISPUTE", "DISPUTE", disputeId,
                hasText(request.resolutionNotes()) ? request.resolutionNotes() : "Updated dispute status",
                Map.of("fromStatus", fromStatus, "toStatus", toStatus));
    }

    // ── J. Notifications & Announcements ──────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AnnouncementDto> listAnnouncements(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        long total = count("SELECT COUNT(*) FROM public.announcements");
        List<AnnouncementDto> items = jdbc.query(
                "SELECT id, title, message, target_role::TEXT, service_zone_id, severity, published_at, expires_at, is_active, created_at " +
                "FROM public.announcements ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, i) -> new AnnouncementDto(
                        rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("message"),
                        rs.getString("target_role"), rs.getObject("service_zone_id", UUID.class),
                        rs.getString("severity"), toInstant(rs.getTimestamp("published_at")),
                        toInstant(rs.getTimestamp("expires_at")), rs.getBoolean("is_active"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                safeSize, safePage * safeSize
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional
    public AnnouncementDto createAnnouncement(CreateAnnouncementRequest request, UUID adminUserId) {
        String role = hasText(request.targetRole()) && !"ALL".equalsIgnoreCase(request.targetRole())
                ? request.targetRole().trim().toUpperCase(Locale.ROOT) : null;
        String severity = hasText(request.severity()) ? request.severity().trim().toUpperCase(Locale.ROOT) : "INFO";
        UUID id = jdbc.queryForObject(
                "INSERT INTO public.announcements (title, message, target_role, service_zone_id, severity, published_at, expires_at, is_active, created_by) " +
                "VALUES (?, ?, ?::public.app_role, ?, ?, NOW(), ?, TRUE, ?) RETURNING id",
                UUID.class, request.title().trim(), request.message().trim(), role, request.serviceZoneId(),
                severity, request.expiresAt() != null ? Timestamp.from(request.expiresAt()) : null, adminUserId
        );
        recordAudit(adminUserId, "CREATE_ANNOUNCEMENT", "ANNOUNCEMENT", id, "Published announcement",
                Map.of("title", request.title().trim(), "targetRole", role != null ? role : "ALL", "severity", severity));
        return jdbc.queryForObject(
                "SELECT id, title, message, target_role::TEXT, service_zone_id, severity, published_at, expires_at, is_active, created_at FROM public.announcements WHERE id = ?",
                (rs, i) -> new AnnouncementDto(rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("message"),
                        rs.getString("target_role"), rs.getObject("service_zone_id", UUID.class), rs.getString("severity"),
                        toInstant(rs.getTimestamp("published_at")), toInstant(rs.getTimestamp("expires_at")),
                        rs.getBoolean("is_active"), toInstant(rs.getTimestamp("created_at"))),
                id
        );
    }

    @Override
    @Transactional
    public void toggleAnnouncement(UUID id, boolean active, UUID adminUserId) {
        int updated = jdbc.update("UPDATE public.announcements SET is_active = ? WHERE id = ?", active, id);
        if (updated == 0) {
            throw new ResourceNotFoundException("Announcement not found: " + id);
        }
        recordAudit(adminUserId, "TOGGLE_ANNOUNCEMENT", "ANNOUNCEMENT", id, "Toggled announcement status",
                Map.of("active", active));
    }

    @Override
    @Transactional
    public BroadcastResultDto broadcastNotification(BroadcastNotificationRequest request, UUID adminUserId) {
        String targetRole = hasText(request.targetRole()) ? request.targetRole().trim().toUpperCase(Locale.ROOT) : "ALL";
        String category = hasText(request.category()) ? request.category().trim().toUpperCase(Locale.ROOT) : "SYSTEM";
        int count;
        if ("ALL".equals(targetRole)) {
            count = jdbc.update(
                    "INSERT INTO public.notifications (recipient_id, channel, category, title, body) " +
                    "SELECT id, 'IN_APP', ?, ?, ? FROM public.profiles WHERE account_status = 'ACTIVE'",
                    category, request.title().trim(), request.body().trim()
            );
        } else {
            count = jdbc.update(
                    "INSERT INTO public.notifications (recipient_id, channel, category, title, body) " +
                    "SELECT DISTINCT p.id, 'IN_APP', ?, ?, ? FROM public.profiles p " +
                    "JOIN public.user_roles ur ON ur.user_id = p.id " +
                    "WHERE p.account_status = 'ACTIVE' AND ur.role::TEXT = ?",
                    category, request.title().trim(), request.body().trim(), targetRole
            );
        }
        recordAudit(adminUserId, "BROADCAST_NOTIFICATION", "NOTIFICATION", null, request.title().trim(),
                Map.of("targetRole", targetRole, "category", category, "recipientCount", count));
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "system:broadcast:" + UUID.randomUUID(),
                        "NOTIFICATION_BROADCAST",
                        com.logistics.platform.events.AdminEventCategory.SYSTEM_ALERTS,
                        adminUserId,
                        "SUPER_ADMIN",
                        null,
                        "NOTIFICATION",
                        null,
                        "Broadcast Sent — " + request.title().trim(),
                        "Sent to " + count + " active " + targetRole + " recipient(s) (" + category + ").",
                        "/super-admin/notifications",
                        Map.of("targetRole", targetRole, "recipientCount", count)
                )
        );
        return new BroadcastResultDto(count, targetRole, category);
    }

    // ── K. Reports & Analytics ────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public ReportsSummaryDto getReportsSummary(String granularity, String fromDate, String toDate) {
        LocalDate to = parseDate(toDate, LocalDate.now(ZoneOffset.UTC));
        LocalDate from = parseDate(fromDate, to.minusDays(29));
        if (from.isAfter(to)) {
            LocalDate tmp = from;
            from = to;
            to = tmp;
        }
        Timestamp tsFrom = Timestamp.from(from.atStartOfDay().toInstant(ZoneOffset.UTC));
        Timestamp tsTo = Timestamp.from(to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC));

        long totalBookings = countWithParams("SELECT COUNT(*) FROM public.bookings WHERE created_at >= ? AND created_at < ?", List.of(tsFrom, tsTo));
        long completed = countWithParams("SELECT COUNT(*) FROM public.bookings WHERE status = 'COMPLETED' AND created_at >= ? AND created_at < ?", List.of(tsFrom, tsTo));
        long cancelled = countWithParams("SELECT COUNT(*) FROM public.bookings WHERE status IN ('CANCELLED_BY_CUSTOMER','CANCELLED_BY_DRIVER','CANCELLED_BY_ADMIN') AND created_at >= ? AND created_at < ?", List.of(tsFrom, tsTo));
        double cancelRate = totalBookings > 0 ? roundPct(cancelled, totalBookings) : 0.0;
        BigDecimal revenue = decimalWithParams("SELECT COALESCE(SUM(amount_inr), 0) FROM public.payments WHERE status = 'CAPTURED' AND signature_verified = TRUE AND created_at >= ? AND created_at < ?", List.of(tsFrom, tsTo));
        BigDecimal refunds = decimalWithParams("SELECT COALESCE(SUM(amount_inr), 0) FROM public.payment_refunds WHERE status IN ('INITIATED','PROCESSED') AND created_at >= ? AND created_at < ?", List.of(tsFrom, tsTo));
        BigDecimal commission = decimalWithParams("SELECT COALESCE(SUM(ABS(amount_inr)), 0) FROM public.driver_earnings WHERE entry_type = 'PLATFORM_COMMISSION' AND created_at >= ? AND created_at < ?", List.of(tsFrom, tsTo));
        BigDecimal payouts = tableExists("driver_payouts")
                ? decimalWithParams("SELECT COALESCE(SUM(amount_inr), 0) FROM public.driver_payouts WHERE status = 'PROCESSED' AND created_at >= ? AND created_at < ?", List.of(tsFrom, tsTo))
                : BigDecimal.ZERO;
        long totalPayments = countWithParams("SELECT COUNT(*) FROM public.payments WHERE created_at >= ? AND created_at < ?", List.of(tsFrom, tsTo));
        long capturedPayments = countWithParams("SELECT COUNT(*) FROM public.payments WHERE status = 'CAPTURED' AND signature_verified = TRUE AND created_at >= ? AND created_at < ?", List.of(tsFrom, tsTo));
        double paySuccess = totalPayments > 0 ? roundPct(capturedPayments, totalPayments) : 0.0;
        long newCustomers = countWithParams("SELECT COUNT(DISTINCT ur.user_id) FROM public.user_roles ur JOIN public.profiles p ON p.id = ur.user_id WHERE ur.role = 'CUSTOMER' AND p.created_at >= ? AND p.created_at < ?", List.of(tsFrom, tsTo));

        String normGran = hasText(granularity) ? granularity.trim().toUpperCase(Locale.ROOT) : "DAILY";
        List<TimeSeriesPointDto> series = aggregateSeries(buildDailySeries(from, to), normGran);
        List<ReportAgentRowDto> topAgents = jdbc.query(
                "SELECT d.id, p.full_name, " +
                "COUNT(CASE WHEN b.status = 'COMPLETED' THEN 1 END) AS completed_cnt, " +
                "COUNT(CASE WHEN b.status = 'CANCELLED_BY_DRIVER' THEN 1 END) AS cancelled_cnt, " +
                "d.rating_avg, " +
                "(SELECT COALESCE(SUM(e.amount_inr),0) FROM public.driver_earnings e WHERE e.driver_id = d.id AND e.entry_type IN ('TRIP_PAYOUT','BONUS','ADJUSTMENT') AND e.created_at >= ? AND e.created_at < ?) AS earnings " +
                "FROM public.driver_profiles d JOIN public.profiles p ON p.id = d.user_id " +
                "LEFT JOIN public.bookings b ON b.driver_id = d.id AND b.created_at >= ? AND b.created_at < ? " +
                "GROUP BY d.id, p.full_name, d.rating_avg ORDER BY completed_cnt DESC, earnings DESC LIMIT 15",
                (rs, i) -> new ReportAgentRowDto(
                        rs.getObject("id", UUID.class), rs.getString("full_name"),
                        rs.getLong("completed_cnt"), rs.getLong("cancelled_cnt"),
                        rs.getBigDecimal("rating_avg"), rs.getBigDecimal("earnings")
                ),
                tsFrom, tsTo, tsFrom, tsTo
        );

        return new ReportsSummaryDto(normGran, from.toString(), to.toString(), totalBookings, completed, cancelled,
                cancelRate, revenue, refunds, commission, payouts, totalPayments, capturedPayments, paySuccess,
                newCustomers, series, topAgents);
    }

    @Override
    @Transactional
    public String exportReportCsv(String reportType, String granularity, String fromDate, String toDate, UUID adminUserId) {
        ReportsSummaryDto report = getReportsSummary(granularity, fromDate, toDate);
        StringBuilder sb = new StringBuilder("Date,Bookings,Completed,Cancelled,Revenue INR,New Customers,Active Agents\n");
        for (TimeSeriesPointDto pt : report.series()) {
            sb.append(csv(pt.label())).append(',')
              .append(pt.bookings()).append(',')
              .append(pt.completed()).append(',')
              .append(pt.cancelled()).append(',')
              .append(csv(pt.revenueInr())).append(',')
              .append(pt.newCustomers()).append(',')
              .append(pt.activeAgents()).append('\n');
        }
        if (tableExists("report_exports")) {
            jdbc.update(
                    "INSERT INTO public.report_exports (requested_by, report_type, export_format, filter_params, row_count, status) " +
                    "VALUES (?, ?, 'CSV', ?::JSONB, ?, 'COMPLETED')",
                    adminUserId,
                    hasText(reportType) ? reportType.trim().toUpperCase(Locale.ROOT) : "BOOKINGS",
                    toJson(Map.of("granularity", report.granularity(), "from", report.fromDate(), "to", report.toDate())),
                    report.series().size()
            );
        }
        return sb.toString();
    }

    // ── L. Enhanced Immutable Audit Logs ──────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AuditLogDto> searchAuditLogs(String search, String action, String resourceType, UUID adminUserId, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        if (hasText(search)) {
            String pat = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(action) LIKE ? OR LOWER(resource_type) LIKE ? OR LOWER(COALESCE(reason,'')) LIKE ?) ");
            params.add(pat);
            params.add(pat);
            params.add(pat);
        }
        if (hasText(action)) {
            where.append(" AND UPPER(action) = ? ");
            params.add(action.trim().toUpperCase(Locale.ROOT));
        }
        if (hasText(resourceType)) {
            where.append(" AND UPPER(resource_type) = ? ");
            params.add(resourceType.trim().toUpperCase(Locale.ROOT));
        }
        if (adminUserId != null) {
            where.append(" AND admin_user_id = ? ");
            params.add(adminUserId);
        }
        long total = countWithParams("SELECT COUNT(*) FROM public.admin_audit_logs " + where, params);
        List<Object> qp = new ArrayList<>(params);
        qp.add(safeSize);
        qp.add(safePage * safeSize);
        List<AuditLogDto> items = jdbc.query(
                "SELECT id, admin_user_id, action, resource_type, resource_id, reason, metadata::TEXT AS metadata_json, created_at " +
                "FROM public.admin_audit_logs " + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                this::mapAuditLog,
                qp.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    // ── M. System Settings & Integration Health ───────────────────────────────

    @Override
    @Transactional
    public void updateSetting(String key, UpdateSettingRequest request, UUID adminUserId) {
        if (!hasText(key) || FORBIDDEN_SETTING_KEY.matcher(key).find()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FORBIDDEN_SETTING_KEY",
                    "Secrets, API keys, passwords, and tokens must never be stored in system_settings.");
        }
        try {
            objectMapper.readTree(request.valueJson());
        } catch (JsonProcessingException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_JSON_VALUE", "valueJson must be valid JSON.");
        }
        jdbc.update(
                "INSERT INTO public.system_settings (setting_key, setting_value, description, is_public, updated_by) " +
                "VALUES (?, ?::JSONB, ?, ?, ?) ON CONFLICT (setting_key) DO UPDATE SET " +
                "setting_value = EXCLUDED.setting_value, description = COALESCE(EXCLUDED.description, public.system_settings.description), " +
                "is_public = EXCLUDED.is_public, updated_by = EXCLUDED.updated_by, updated_at = NOW()",
                key.trim(), request.valueJson(), request.description(), request.isPublic(), adminUserId
        );
        recordAudit(adminUserId, "UPDATE_SYSTEM_SETTING", "SYSTEM_SETTING", null, request.reason().trim(),
                Map.of("settingKey", key.trim(), "isPublic", request.isPublic()));
    }

    @Override
    @Transactional(readOnly = true)
    public SystemHealthDto getSystemHealth() {
        boolean dbOk = false;
        try {
            Integer one = jdbc.queryForObject("SELECT 1", Integer.class);
            dbOk = Integer.valueOf(1).equals(one);
        } catch (Exception ignored) {
            dbOk = false;
        }
        return UnconfiguredAdminOperationsService.buildSafeHealth(environment, dbOk);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private List<TimeSeriesPointDto> buildDailySeries(LocalDate from, LocalDate to) {
        Timestamp tsFrom = Timestamp.from(from.atStartOfDay().toInstant(ZoneOffset.UTC));
        Timestamp tsTo = Timestamp.from(to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC));
        Map<String, long[]> bookMap = new LinkedHashMap<>();
        Map<String, BigDecimal> revMap = new LinkedHashMap<>();
        Map<String, Long> custMap = new LinkedHashMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            String key = d.toString();
            bookMap.put(key, new long[]{0, 0, 0});
            revMap.put(key, BigDecimal.ZERO);
            custMap.put(key, 0L);
        }
        jdbc.query(
                "SELECT TO_CHAR(DATE_TRUNC('day', created_at AT TIME ZONE 'UTC'), 'YYYY-MM-DD') AS day, " +
                "COUNT(*) AS total, COUNT(CASE WHEN status = 'COMPLETED' THEN 1 END) AS comp, " +
                "COUNT(CASE WHEN status IN ('CANCELLED_BY_CUSTOMER','CANCELLED_BY_DRIVER','CANCELLED_BY_ADMIN') THEN 1 END) AS canc " +
                "FROM public.bookings WHERE created_at >= ? AND created_at < ? GROUP BY 1",
                rs -> {
                    long[] arr = bookMap.get(rs.getString("day"));
                    if (arr != null) {
                        arr[0] = rs.getLong("total");
                        arr[1] = rs.getLong("comp");
                        arr[2] = rs.getLong("canc");
                    }
                },
                tsFrom, tsTo
        );
        jdbc.query(
                "SELECT TO_CHAR(DATE_TRUNC('day', created_at AT TIME ZONE 'UTC'), 'YYYY-MM-DD') AS day, " +
                "COALESCE(SUM(amount_inr), 0) AS rev FROM public.payments " +
                "WHERE status = 'CAPTURED' AND signature_verified = TRUE AND created_at >= ? AND created_at < ? GROUP BY 1",
                rs -> {
                    String day = rs.getString("day");
                    if (revMap.containsKey(day)) {
                        revMap.put(day, rs.getBigDecimal("rev"));
                    }
                },
                tsFrom, tsTo
        );
        jdbc.query(
                "SELECT TO_CHAR(DATE_TRUNC('day', p.created_at AT TIME ZONE 'UTC'), 'YYYY-MM-DD') AS day, " +
                "COUNT(DISTINCT ur.user_id) AS cnt FROM public.user_roles ur JOIN public.profiles p ON p.id = ur.user_id " +
                "WHERE ur.role = 'CUSTOMER' AND p.created_at >= ? AND p.created_at < ? GROUP BY 1",
                rs -> {
                    String day = rs.getString("day");
                    if (custMap.containsKey(day)) {
                        custMap.put(day, rs.getLong("cnt"));
                    }
                },
                tsFrom, tsTo
        );
        long onlineAgents = count("SELECT COUNT(*) FROM public.driver_profiles WHERE is_active = TRUE AND availability_status IN ('ONLINE','ON_TRIP')");
        List<TimeSeriesPointDto> result = new ArrayList<>();
        for (String day : bookMap.keySet()) {
            long[] arr = bookMap.get(day);
            result.add(new TimeSeriesPointDto(day, arr[0], arr[1], arr[2], revMap.get(day), custMap.get(day), onlineAgents));
        }
        return result;
    }

    private PricingRuleDto fetchPricingRule(UUID id) {
        return jdbc.queryForObject(
                "SELECT pr.id, pr.service_zone_id, sz.name AS zone_name, pr.vehicle_category_id, vc.code, vc.display_name, " +
                "vc.max_payload_kg, pr.base_fare_inr, pr.base_distance_km, pr.per_km_rate_inr, pr.per_min_waiting_inr, " +
                "pr.minimum_fare_inr, pr.surge_multiplier_cap, pr.platform_commission_pct, pr.tax_pct, " +
                "pr.effective_from, pr.effective_to, pr.is_active, pr.updated_at " +
                "FROM public.pricing_rules pr JOIN public.vehicle_categories vc ON vc.id = pr.vehicle_category_id " +
                "LEFT JOIN public.service_zones sz ON sz.id = pr.service_zone_id WHERE pr.id = ?",
                this::mapPricingRule, id
        );
    }

    private UUID resolveCategoryId(String code) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.vehicle_categories WHERE code = ?",
                (rs, i) -> rs.getObject(1, UUID.class),
                code
        );
        if (ids.isEmpty()) {
            throw new ResourceNotFoundException("Vehicle category not found: " + code);
        }
        return ids.getFirst();
    }

    private String bookingSelectSql(String whereClause) {
        return "SELECT b.id, b.booking_number, b.customer_id, cp_p.full_name AS customer_name, " +
                "b.driver_id, dp_p.full_name AS driver_name, vc.display_name AS vehicle_category, " +
                "b.status::TEXT, b.quoted_amount_inr, b.final_amount_inr, " +
                "(SELECT pay.status::TEXT FROM public.payments pay WHERE pay.booking_id = b.id ORDER BY pay.created_at DESC LIMIT 1) AS payment_status, " +
                "b.created_at FROM public.bookings b " +
                "JOIN public.customer_profiles cp ON cp.id = b.customer_id JOIN public.profiles cp_p ON cp_p.id = cp.user_id " +
                "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " +
                "LEFT JOIN public.driver_profiles dp ON dp.id = b.driver_id LEFT JOIN public.profiles dp_p ON dp_p.id = dp.user_id " + whereClause;
    }

    private String paymentSelectSql(String whereClause) {
        return "SELECT pay.id, pay.booking_id, b.booking_number, pay.customer_id, cp_p.full_name AS customer_name, " +
                "pay.amount_inr, pay.currency, pay.payment_method::TEXT, pay.status::TEXT, " +
                "pay.razorpay_order_id, pay.razorpay_payment_id, pay.signature_verified, pay.failure_reason, " +
                "pay.paid_at, pay.created_at FROM public.payments pay " +
                "JOIN public.bookings b ON b.id = pay.booking_id " +
                "JOIN public.customer_profiles cp ON cp.id = pay.customer_id " +
                "JOIN public.profiles cp_p ON cp_p.id = cp.user_id " + whereClause;
    }

    private BookingSummaryDto mapBookingSummary(ResultSet rs, int i) throws SQLException {
        return new BookingSummaryDto(
                rs.getObject("id", UUID.class), rs.getString("booking_number"),
                rs.getObject("customer_id", UUID.class), rs.getString("customer_name"),
                rs.getObject("driver_id", UUID.class), rs.getString("driver_name"),
                rs.getString("vehicle_category"), rs.getString("status"),
                rs.getBigDecimal("quoted_amount_inr"), rs.getBigDecimal("final_amount_inr"),
                rs.getString("payment_status"), toInstant(rs.getTimestamp("created_at"))
        );
    }

    private PaymentSummaryDto mapPaymentSummary(ResultSet rs, int i) throws SQLException {
        return new PaymentSummaryDto(
                rs.getObject("id", UUID.class), rs.getObject("booking_id", UUID.class),
                rs.getString("booking_number"), rs.getObject("customer_id", UUID.class),
                rs.getString("customer_name"), rs.getBigDecimal("amount_inr"),
                rs.getString("currency"), rs.getString("payment_method"), rs.getString("status"),
                rs.getString("razorpay_order_id"), rs.getString("razorpay_payment_id"),
                rs.getBoolean("signature_verified"), rs.getString("failure_reason"),
                toInstant(rs.getTimestamp("paid_at")), toInstant(rs.getTimestamp("created_at"))
        );
    }

    private RefundDto mapRefund(ResultSet rs, int i) throws SQLException {
        return new RefundDto(
                rs.getObject("id", UUID.class), rs.getObject("payment_id", UUID.class),
                rs.getString("booking_number"), rs.getString("razorpay_refund_id"),
                rs.getBigDecimal("amount_inr"), rs.getString("status"), rs.getString("reason"),
                rs.getObject("initiated_by", UUID.class), toInstant(rs.getTimestamp("processed_at")),
                toInstant(rs.getTimestamp("created_at"))
        );
    }

    private PricingRuleDto mapPricingRule(ResultSet rs, int i) throws SQLException {
        return new PricingRuleDto(
                rs.getObject("id", UUID.class), rs.getObject("service_zone_id", UUID.class),
                rs.getString("zone_name"), rs.getObject("vehicle_category_id", UUID.class),
                rs.getString("code"), rs.getString("display_name"), rs.getBigDecimal("max_payload_kg"),
                rs.getBigDecimal("base_fare_inr"), rs.getBigDecimal("base_distance_km"),
                rs.getBigDecimal("per_km_rate_inr"), rs.getBigDecimal("per_min_waiting_inr"),
                rs.getBigDecimal("minimum_fare_inr"), rs.getBigDecimal("surge_multiplier_cap"),
                rs.getBigDecimal("platform_commission_pct"), rs.getBigDecimal("tax_pct"),
                toInstant(rs.getTimestamp("effective_from")), toInstant(rs.getTimestamp("effective_to")),
                rs.getBoolean("is_active"), toInstant(rs.getTimestamp("updated_at"))
        );
    }

    private AuditLogDto mapAuditLog(ResultSet rs, int i) throws SQLException {
        return new AuditLogDto(
                rs.getObject("id", UUID.class), rs.getObject("admin_user_id", UUID.class),
                rs.getString("action"), rs.getString("resource_type"), rs.getObject("resource_id", UUID.class),
                rs.getString("reason"), parseMetadata(rs.getString("metadata_json")),
                toInstant(rs.getTimestamp("created_at"))
        );
    }

    private void recordAudit(UUID adminUserId, String action, String resourceType, UUID resourceId, String reason, Map<String, Object> metadata) {
        jdbc.update(
                "INSERT INTO public.admin_audit_logs (admin_user_id, action, resource_type, resource_id, reason, metadata) VALUES (?, ?, ?, ?, ?, ?::JSONB)",
                adminUserId, action, resourceType, resourceId, reason, toJson(metadata != null ? metadata : Collections.emptyMap())
        );
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "JSON_SERIALIZATION_ERROR", "Failed to serialize JSON payload.");
        }
    }

    private Map<String, Object> parseMetadata(String json) {
        if (!hasText(json)) return Collections.emptyMap();
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException ex) {
            return Collections.emptyMap();
        }
    }

    private boolean tableExists(String tableName) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                Boolean.class, tableName
        );
        return Boolean.TRUE.equals(exists);
    }

    private boolean columnExists(String tableName, String columnName) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND table_name = ? AND column_name = ?)",
                Boolean.class, tableName, columnName
        );
        return Boolean.TRUE.equals(exists);
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value != null ? value : 0L;
    }

    private long countWithParams(String sql, List<Object> params) {
        Long value = jdbc.queryForObject(sql, Long.class, params.toArray());
        return value != null ? value : 0L;
    }

    private BigDecimal decimal(String sql) {
        BigDecimal value = jdbc.queryForObject(sql, BigDecimal.class);
        return value != null ? value : BigDecimal.ZERO;
    }

    private BigDecimal decimalWithParams(String sql, List<Object> params) {
        BigDecimal value = jdbc.queryForObject(sql, BigDecimal.class, params.toArray());
        return value != null ? value : BigDecimal.ZERO;
    }

    private static Double getNullableDouble(ResultSet rs, String col) throws SQLException {
        Object val = rs.getObject(col);
        return val instanceof Number n ? n.doubleValue() : null;
    }

    private static double roundPct(long part, long total) {
        return BigDecimal.valueOf(part * 100.0 / total).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static LocalDate parseDate(String raw, LocalDate fallback) {
        if (!hasText(raw)) return fallback;
        try {
            return LocalDate.parse(raw.trim());
        } catch (Exception ex) {
            return fallback;
        }
    }

    private static List<TimeSeriesPointDto> aggregateSeries(List<TimeSeriesPointDto> daily, String granularity) {
        if (daily.isEmpty() || "DAILY".equals(granularity)) {
            return daily;
        }
        Map<String, TimeSeriesPointDto> buckets = new LinkedHashMap<>();
        for (TimeSeriesPointDto pt : daily) {
            LocalDate date = LocalDate.parse(pt.label());
            String bucketKey;
            if ("MONTHLY".equals(granularity)) {
                bucketKey = String.format("%04d-%02d", date.getYear(), date.getMonthValue());
            } else if ("WEEKLY".equals(granularity)) {
                LocalDate weekStart = date.minusDays(date.getDayOfWeek().getValue() - 1L);
                bucketKey = weekStart.toString();
            } else {
                bucketKey = pt.label();
            }
            TimeSeriesPointDto existing = buckets.get(bucketKey);
            if (existing == null) {
                buckets.put(bucketKey, new TimeSeriesPointDto(
                        bucketKey, pt.bookings(), pt.completed(), pt.cancelled(),
                        pt.revenueInr(), pt.newCustomers(), pt.activeAgents()
                ));
            } else {
                buckets.put(bucketKey, new TimeSeriesPointDto(
                        bucketKey,
                        existing.bookings() + pt.bookings(),
                        existing.completed() + pt.completed(),
                        existing.cancelled() + pt.cancelled(),
                        existing.revenueInr().add(pt.revenueInr()),
                        existing.newCustomers() + pt.newCustomers(),
                        Math.max(existing.activeAgents(), pt.activeAgents())
                ));
            }
        }
        return new ArrayList<>(buckets.values());
    }

    static List<TimeSeriesPointDto> aggregateSeriesForTest(List<TimeSeriesPointDto> daily, String granularity) {
        return aggregateSeries(daily, granularity);
    }

    static String maskPhone(String phone) {
        if (!hasText(phone)) return null;
        String trimmed = phone.trim();
        if (trimmed.length() <= 4) return "****";
        return "******" + trimmed.substring(trimmed.length() - 4);
    }

    static String maskUpi(String upi) {
        if (!hasText(upi) || !upi.contains("@")) return upi;
        String[] parts = upi.split("@", 2);
        String prefix = parts[0].length() <= 2 ? "**" : parts[0].substring(0, 2) + "***";
        return prefix + "@" + parts[1];
    }

    static String csv(Object value) {
        String s = value == null ? "" : String.valueOf(value);
        if (!s.isEmpty() && (s.charAt(0) == '=' || s.charAt(0) == '+' || s.charAt(0) == '-' || s.charAt(0) == '@')) {
            s = "'" + s;
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private static int clampSize(int size) {
        if (size <= 0) return 20;
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private static <T> PageResponse<T> buildPage(List<T> items, int page, int size, long total) {
        int totalPages = size > 0 ? (int) Math.ceil((double) total / size) : 0;
        return new PageResponse<>(items, page, size, total, totalPages, page + 1 < totalPages, page > 0);
    }
}
