package com.logistics.platform.admin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.admin.dto.AdminDashboardDto;
import com.logistics.platform.admin.dto.AdminDtos.AdminMarkAllReadDto;
import com.logistics.platform.admin.dto.AdminDtos.AdminNotificationDto;
import com.logistics.platform.admin.dto.AdminDtos.AdminUnreadCountDto;
import com.logistics.platform.admin.dto.AdminDtos.AuditLogDto;
import com.logistics.platform.admin.dto.AdminDtos.BookingDetailDto;
import com.logistics.platform.admin.dto.AdminDtos.BookingHistoryDto;
import com.logistics.platform.admin.dto.AdminDtos.BookingStopDto;
import com.logistics.platform.admin.dto.AdminDtos.BookingSummaryDto;
import com.logistics.platform.admin.dto.AdminDtos.CustomerDetailDto;
import com.logistics.platform.admin.dto.AdminDtos.CustomerSummaryDto;
import com.logistics.platform.admin.dto.AdminDtos.DisputeDto;
import com.logistics.platform.admin.dto.AdminDtos.DriverDetailDto;
import com.logistics.platform.admin.dto.AdminDtos.DriverDocumentDto;
import com.logistics.platform.admin.dto.AdminDtos.DriverSummaryDto;
import com.logistics.platform.admin.dto.AdminDtos.KycDecisionResponse;
import com.logistics.platform.admin.dto.AdminDtos.ServiceZoneDto;
import com.logistics.platform.admin.dto.AdminDtos.SupportTicketDto;
import com.logistics.platform.admin.dto.AdminDtos.SystemSettingDto;
import com.logistics.platform.admin.dto.AdminDtos.VehicleCategoryDto;
import com.logistics.platform.admin.dto.AdminDtos.VehicleSummaryDto;
import com.logistics.platform.common.constants.TwoWheelerCategory;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.common.response.PageResponse;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * PostgreSQL-backed Super Admin query and workflow service aligned with the
 * canonical 35-table schema under {@code database/supabase/migrations/}.
 * Wired by {@link com.logistics.platform.admin.config.AdminQueryServiceConfig}
 * whenever a {@link DataSource} bean is present (e.g. {@code dev-db} or {@code prod}).
 */
public class PostgresAdminQueryService implements AdminQueryService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public PostgresAdminQueryService(DataSource dataSource, ObjectMapper objectMapper) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public AdminDashboardDto getDashboard() {
        long customers = count(
                "SELECT COUNT(DISTINCT c.id) FROM public.customer_profiles c " +
                "JOIN public.profiles p ON p.id = c.user_id " +
                "JOIN public.user_roles ur ON ur.user_id = p.id " +
                "WHERE ur.role = 'CUSTOMER'"
        );
        long drivers = count("SELECT COUNT(*) FROM public.driver_profiles");
        long verifiedDrivers = count("SELECT COUNT(*) FROM public.driver_profiles WHERE kyc_status = 'APPROVED'");
        long pendingKyc = count("SELECT COUNT(*) FROM public.driver_documents WHERE verification_status = 'PENDING'");
        long vehicles = count("SELECT COUNT(*) FROM public.vehicles WHERE is_active = TRUE");
        long activeBookings = count(
                "SELECT COUNT(*) FROM public.bookings WHERE status IN " +
                "('REQUESTED','SEARCHING_DRIVER','DRIVER_ASSIGNED','DRIVER_ARRIVED_PICKUP','LOADING','IN_TRANSIT','ARRIVED_DROP')"
        );
        long completedBookings = count("SELECT COUNT(*) FROM public.bookings WHERE status = 'COMPLETED'");
        long cancelledBookings = count(
                "SELECT COUNT(*) FROM public.bookings WHERE status IN " +
                "('CANCELLED_BY_CUSTOMER','CANCELLED_BY_DRIVER','CANCELLED_BY_ADMIN')"
        );
        BigDecimal revenue = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount_inr), 0) FROM public.payments WHERE status = 'CAPTURED' AND signature_verified = TRUE",
                BigDecimal.class
        );
        long pendingDisputes = count("SELECT COUNT(*) FROM public.disputes WHERE status IN ('OPEN','UNDER_REVIEW')");

        return new AdminDashboardDto(
                customers,
                drivers,
                verifiedDrivers,
                pendingKyc,
                vehicles,
                activeBookings,
                completedBookings,
                cancelledBookings,
                revenue != null ? revenue : BigDecimal.ZERO,
                pendingDisputes
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CustomerSummaryDto> listCustomers(String search, String status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE ur.role = 'CUSTOMER' ");
        if (hasText(search)) {
            String pattern = "%" + search.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(p.full_name) LIKE ? OR LOWER(COALESCE(p.email,'')) LIKE ? OR COALESCE(p.phone,'') LIKE ? OR LOWER(COALESCE(c.company_name,'')) LIKE ?) ");
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }
        if (hasText(status)) {
            where.append(" AND p.account_status::TEXT = ? ");
            params.add(status.trim().toUpperCase());
        }

        long total = countWithParams(
                "SELECT COUNT(DISTINCT c.id) FROM public.customer_profiles c " +
                "JOIN public.profiles p ON p.id = c.user_id " +
                "JOIN public.user_roles ur ON ur.user_id = p.id " + where,
                params
        );

        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(safePage * safeSize);

        List<CustomerSummaryDto> items = jdbc.query(
                "SELECT c.id, c.user_id, p.full_name, p.email, p.phone, c.customer_type, c.company_name, " +
                "c.gst_number, c.default_city, p.account_status::TEXT, " +
                "(SELECT COUNT(*) FROM public.bookings b WHERE b.customer_id = c.id) AS bookings_count, c.created_at " +
                "FROM public.customer_profiles c JOIN public.profiles p ON p.id = c.user_id " +
                "JOIN public.user_roles ur ON ur.user_id = p.id " + where +
                " ORDER BY c.created_at DESC LIMIT ? OFFSET ?",
                (rs, i) -> new CustomerSummaryDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("user_id", UUID.class),
                        rs.getString("full_name"),
                        rs.getString("email"),
                        rs.getString("phone"),
                        rs.getString("customer_type"),
                        rs.getString("company_name"),
                        rs.getString("gst_number"),
                        rs.getString("default_city"),
                        rs.getString("account_status"),
                        rs.getLong("bookings_count"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                queryParams.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerDetailDto getCustomer(UUID customerId) {
        List<CustomerDetailDto> rows = jdbc.query(
                "SELECT c.id, c.user_id, p.full_name, p.email, p.phone, c.customer_type, c.company_name, " +
                "c.gst_number, c.default_city, c.billing_address, p.account_status::TEXT, " +
                "(SELECT COUNT(*) FROM public.bookings b WHERE b.customer_id = c.id) AS bookings_count, c.created_at " +
                "FROM public.customer_profiles c JOIN public.profiles p ON p.id = c.user_id WHERE c.id = ?",
                (rs, i) -> {
                    CustomerSummaryDto profile = new CustomerSummaryDto(
                            rs.getObject("id", UUID.class),
                            rs.getObject("user_id", UUID.class),
                            rs.getString("full_name"),
                            rs.getString("email"),
                            rs.getString("phone"),
                            rs.getString("customer_type"),
                            rs.getString("company_name"),
                            rs.getString("gst_number"),
                            rs.getString("default_city"),
                            rs.getString("account_status"),
                            rs.getLong("bookings_count"),
                            toInstant(rs.getTimestamp("created_at"))
                    );
                    return new CustomerDetailDto(profile, rs.getString("billing_address"), List.of());
                },
                customerId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Customer not found: " + customerId);
        }
        CustomerDetailDto base = rows.getFirst();
        List<BookingSummaryDto> recent = jdbc.query(
                bookingSelectSql("WHERE b.customer_id = ?") + " ORDER BY b.created_at DESC LIMIT 20",
                this::mapBookingSummary,
                customerId
        );
        return new CustomerDetailDto(base.profile(), base.billingAddress(), recent);
    }

    @Override
    @Transactional
    public void updateCustomerStatus(UUID customerId, String status, String reason, UUID adminUserId) {
        List<UUID> userIds = jdbc.query(
                "SELECT user_id FROM public.customer_profiles WHERE id = ?",
                (rs, i) -> rs.getObject("user_id", UUID.class),
                customerId
        );
        if (userIds.isEmpty()) {
            throw new ResourceNotFoundException("Customer not found: " + customerId);
        }
        UUID targetUserId = userIds.getFirst();
        jdbc.update(
                "UPDATE public.profiles SET account_status = ?::public.account_status WHERE id = ?",
                status.trim().toUpperCase(),
                targetUserId
        );
        recordAudit(adminUserId, "UPDATE_CUSTOMER_STATUS", "CUSTOMER", customerId, reason,
                Map.of("newStatus", status.trim().toUpperCase()));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DriverSummaryDto> listDrivers(String search, String kycStatus, String availability, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        if (hasText(search)) {
            String pattern = "%" + search.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(p.full_name) LIKE ? OR LOWER(COALESCE(p.email,'')) LIKE ? OR LOWER(COALESCE(d.license_number,'')) LIKE ?) ");
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }
        if (hasText(kycStatus)) {
            where.append(" AND d.kyc_status::TEXT = ? ");
            params.add(kycStatus.trim().toUpperCase());
        }
        if (hasText(availability)) {
            where.append(" AND d.availability_status::TEXT = ? ");
            params.add(availability.trim().toUpperCase());
        }

        long total = countWithParams(
                "SELECT COUNT(*) FROM public.driver_profiles d JOIN public.profiles p ON p.id = d.user_id " + where,
                params
        );
        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(safePage * safeSize);

        List<DriverSummaryDto> items = jdbc.query(
                "SELECT d.id, d.user_id, p.full_name, p.email, p.phone, d.license_number, d.kyc_status::TEXT, " +
                "d.availability_status::TEXT, d.operating_city, d.rating_avg, d.completed_trips_count, d.is_active, d.created_at " +
                "FROM public.driver_profiles d JOIN public.profiles p ON p.id = d.user_id " + where +
                " ORDER BY d.created_at DESC LIMIT ? OFFSET ?",
                (rs, i) -> new DriverSummaryDto(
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
                        rs.getInt("completed_trips_count"),
                        rs.getBoolean("is_active"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                queryParams.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public DriverDetailDto getDriver(UUID driverId) {
        List<DriverSummaryDto> rows = jdbc.query(
                "SELECT d.id, d.user_id, p.full_name, p.email, p.phone, d.license_number, d.kyc_status::TEXT, " +
                "d.availability_status::TEXT, d.operating_city, d.rating_avg, d.completed_trips_count, d.is_active, d.created_at " +
                "FROM public.driver_profiles d JOIN public.profiles p ON p.id = d.user_id WHERE d.id = ?",
                (rs, i) -> new DriverSummaryDto(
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
                        rs.getInt("completed_trips_count"),
                        rs.getBoolean("is_active"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                driverId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Driver not found: " + driverId);
        }
        List<DriverDocumentDto> docs = jdbc.query(
                "SELECT dd.id, dd.driver_id, p.full_name AS driver_name, dd.document_type::TEXT, dd.storage_bucket, " +
                "dd.storage_path, dd.mime_type, dd.file_size_bytes, dd.verification_status::TEXT, dd.rejection_reason, " +
                "dd.reviewed_at, dd.created_at FROM public.driver_documents dd " +
                "JOIN public.driver_profiles d ON d.id = dd.driver_id " +
                "JOIN public.profiles p ON p.id = d.user_id WHERE dd.driver_id = ? ORDER BY dd.created_at DESC",
                this::mapDriverDoc,
                driverId
        );
        List<BookingSummaryDto> recent = jdbc.query(
                bookingSelectSql("WHERE b.driver_id = ?") + " ORDER BY b.created_at DESC LIMIT 20",
                this::mapBookingSummary,
                driverId
        );
        return new DriverDetailDto(rows.getFirst(), docs, recent);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<VehicleSummaryDto> listVehicles(String search, String categoryCode, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        if (hasText(search)) {
            String pattern = "%" + search.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(v.registration_number) LIKE ? OR LOWER(p.full_name) LIKE ?) ");
            params.add(pattern);
            params.add(pattern);
        }
        if (hasText(categoryCode)) {
            TwoWheelerCategory approved = TwoWheelerCategory.requireAllowed(categoryCode);
            where.append(" AND vc.code = ? ");
            params.add(approved.name());
        } else {
            where.append(" AND vc.code IN ('MOTORCYCLE', 'SCOOTER', 'ELECTRIC_TWO_WHEELER') ");
        }
        long total = countWithParams(
                "SELECT COUNT(*) FROM public.vehicles v JOIN public.driver_profiles d ON d.id = v.driver_id " +
                "JOIN public.profiles p ON p.id = d.user_id JOIN public.vehicle_categories vc ON vc.id = v.category_id " + where,
                params
        );
        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(safePage * safeSize);

        List<VehicleSummaryDto> items = jdbc.query(
                "SELECT v.id, v.driver_id, p.full_name AS driver_name, v.category_id, vc.display_name AS category_name, " +
                "v.registration_number, v.make, v.model, v.payload_capacity_kg, v.compliance_status::TEXT, " +
                "v.compliance_reviewed_at, v.compliance_reviewed_by, v.compliance_rejection_reason, " +
                "v.is_available, v.is_active, v.created_at " +
                "FROM public.vehicles v JOIN public.driver_profiles d ON d.id = v.driver_id " +
                "JOIN public.profiles p ON p.id = d.user_id JOIN public.vehicle_categories vc ON vc.id = v.category_id " + where +
                " ORDER BY v.created_at DESC LIMIT ? OFFSET ?",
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
                queryParams.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookingSummaryDto> listBookings(String search, String status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        if (hasText(search)) {
            String pattern = "%" + search.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(b.booking_number) LIKE ? OR LOWER(cp_p.full_name) LIKE ?) ");
            params.add(pattern);
            params.add(pattern);
        }
        if (hasText(status)) {
            where.append(" AND b.status::TEXT = ? ");
            params.add(status.trim().toUpperCase());
        }
        long total = countWithParams(
                "SELECT COUNT(*) FROM public.bookings b " +
                "JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                "JOIN public.profiles cp_p ON cp_p.id = cp.user_id " + where,
                params
        );
        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(safePage * safeSize);

        List<BookingSummaryDto> items = jdbc.query(
                bookingSelectSql(where.toString()) + " ORDER BY b.created_at DESC LIMIT ? OFFSET ?",
                this::mapBookingSummary,
                queryParams.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingDetailDto getBooking(UUID bookingId) {
        List<BookingSummaryDto> summaries = jdbc.query(
                bookingSelectSql("WHERE b.id = ?"),
                this::mapBookingSummary,
                bookingId
        );
        if (summaries.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        List<BookingStopDto> stops = jdbc.query(
                "SELECT id, stop_type::TEXT, sequence_order, address_line, contact_name, contact_phone, latitude, longitude " +
                "FROM public.booking_stops WHERE booking_id = ? ORDER BY sequence_order ASC",
                (rs, i) -> new BookingStopDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("stop_type"),
                        rs.getInt("sequence_order"),
                        rs.getString("address_line"),
                        rs.getString("contact_name"),
                        rs.getString("contact_phone"),
                        rs.getDouble("latitude"),
                        rs.getDouble("longitude")
                ),
                bookingId
        );
        List<BookingHistoryDto> history = jdbc.query(
                "SELECT id, from_status::TEXT, to_status::TEXT, reason, created_at " +
                "FROM public.booking_status_history WHERE booking_id = ? ORDER BY created_at DESC",
                (rs, i) -> new BookingHistoryDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("from_status"),
                        rs.getString("to_status"),
                        rs.getString("reason"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                bookingId
        );
        return jdbc.queryForObject(
                "SELECT b.goods_description, b.estimated_distance_km, fb.base_fare_inr, fb.distance_fare_inr, " +
                "fb.waiting_charge_inr, fb.tax_inr, fb.total_inr FROM public.bookings b " +
                "LEFT JOIN public.fare_breakdowns fb ON fb.booking_id = b.id WHERE b.id = ?",
                (rs, i) -> new BookingDetailDto(
                        summaries.getFirst(),
                        rs.getString("goods_description"),
                        rs.getBigDecimal("estimated_distance_km"),
                        rs.getBigDecimal("base_fare_inr"),
                        rs.getBigDecimal("distance_fare_inr"),
                        rs.getBigDecimal("waiting_charge_inr"),
                        rs.getBigDecimal("tax_inr"),
                        rs.getBigDecimal("total_inr"),
                        stops,
                        history
                ),
                bookingId
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DriverDocumentDto> listKycQueue(String status, int page, int size) {
        return listKycQueue(status, null, null, true, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DriverDocumentDto> listKycQueue(
            String status, String search, String documentType, boolean includeVehicleDocs, int page, int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();

        String baseUnion = includeVehicleDocs
                ? "SELECT dd.id, dd.driver_id, p.full_name AS driver_name, p.phone AS driver_phone, " +
                  "dd.document_type::TEXT AS document_type, dd.storage_bucket, dd.storage_path, dd.mime_type, " +
                  "dd.file_size_bytes, dd.verification_status::TEXT AS verification_status, dd.rejection_reason, " +
                  "dd.reviewed_at, dd.created_at, 'DRIVER' AS source_type, NULL::UUID AS vehicle_id, " +
                  "NULL::TEXT AS vehicle_reg " +
                  "FROM public.driver_documents dd " +
                  "JOIN public.driver_profiles d ON d.id = dd.driver_id " +
                  "JOIN public.profiles p ON p.id = d.user_id " +
                  "UNION ALL " +
                  "SELECT vd.id, v.driver_id, p.full_name AS driver_name, p.phone AS driver_phone, " +
                  "vd.document_type::TEXT AS document_type, vd.storage_bucket, vd.storage_path, vd.mime_type, " +
                  "vd.file_size_bytes, vd.verification_status::TEXT AS verification_status, vd.rejection_reason, " +
                  "vd.reviewed_at, vd.created_at, 'VEHICLE' AS source_type, v.id AS vehicle_id, " +
                  "v.registration_number AS vehicle_reg " +
                  "FROM public.vehicle_documents vd " +
                  "JOIN public.vehicles v ON v.id = vd.vehicle_id " +
                  "JOIN public.driver_profiles d ON d.id = v.driver_id " +
                  "JOIN public.profiles p ON p.id = d.user_id"
                : "SELECT dd.id, dd.driver_id, p.full_name AS driver_name, p.phone AS driver_phone, " +
                  "dd.document_type::TEXT AS document_type, dd.storage_bucket, dd.storage_path, dd.mime_type, " +
                  "dd.file_size_bytes, dd.verification_status::TEXT AS verification_status, dd.rejection_reason, " +
                  "dd.reviewed_at, dd.created_at, 'DRIVER' AS source_type, NULL::UUID AS vehicle_id, " +
                  "NULL::TEXT AS vehicle_reg " +
                  "FROM public.driver_documents dd " +
                  "JOIN public.driver_profiles d ON d.id = dd.driver_id " +
                  "JOIN public.profiles p ON p.id = d.user_id";

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        if (hasText(status)) {
            where.append(" AND docs.verification_status = ? ");
            params.add(status.trim().toUpperCase());
        }
        if (hasText(documentType) && !"ALL".equalsIgnoreCase(documentType.trim())) {
            where.append(" AND UPPER(docs.document_type) = ? ");
            params.add(documentType.trim().toUpperCase());
        }
        if (hasText(search)) {
            String pattern = "%" + search.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(COALESCE(docs.driver_name,'')) LIKE ? " +
                    "OR LOWER(COALESCE(docs.driver_phone,'')) LIKE ? " +
                    "OR LOWER(COALESCE(docs.storage_path,'')) LIKE ? " +
                    "OR LOWER(COALESCE(docs.document_type,'')) LIKE ? " +
                    "OR LOWER(COALESCE(docs.vehicle_reg,'')) LIKE ?) ");
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }

        long total = countWithParams("SELECT COUNT(*) FROM (" + baseUnion + ") docs " + where, params);
        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(safePage * safeSize);

        List<DriverDocumentDto> items = jdbc.query(
                "SELECT docs.id, docs.driver_id, docs.driver_name, docs.document_type, docs.storage_bucket, " +
                "docs.storage_path, docs.mime_type, docs.file_size_bytes, docs.verification_status, " +
                "docs.rejection_reason, docs.reviewed_at, docs.created_at, docs.source_type, " +
                "docs.vehicle_id, docs.vehicle_reg " +
                "FROM (" + baseUnion + ") docs " + where +
                " ORDER BY docs.created_at DESC, docs.id ASC LIMIT ? OFFSET ?",
                (rs, i) -> {
                    String path = rs.getString("storage_path");
                    String fileName = path != null && path.contains("/") ? path.substring(path.lastIndexOf('/') + 1) : path;
                    return new DriverDocumentDto(
                            rs.getObject("id", UUID.class),
                            rs.getObject("driver_id", UUID.class),
                            rs.getString("driver_name"),
                            rs.getString("document_type"),
                            rs.getString("storage_bucket"),
                            path,
                            rs.getString("mime_type"),
                            rs.getLong("file_size_bytes"),
                            rs.getString("verification_status"),
                            rs.getString("rejection_reason"),
                            toInstant(rs.getTimestamp("reviewed_at")),
                            toInstant(rs.getTimestamp("created_at")),
                            fileName,
                            rs.getString("source_type"),
                            rs.getObject("vehicle_id", UUID.class),
                            rs.getString("vehicle_reg")
                    );
                },
                queryParams.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional
    public KycDecisionResponse approveKyc(UUID documentId, String notes, UUID adminUserId) {
        return decideKyc(documentId, "APPROVED", notes, adminUserId);
    }

    @Override
    @Transactional
    public KycDecisionResponse rejectKyc(UUID documentId, String reason, UUID adminUserId) {
        if (!hasText(reason) || reason.trim().length() < 5) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REJECTION_REASON_REQUIRED",
                    "A rejection reason of at least 5 characters is mandatory.");
        }
        return decideKyc(documentId, "REJECTED", reason.trim(), adminUserId);
    }

    private KycDecisionResponse decideKyc(UUID documentId, String newStatus, String reason, UUID adminUserId) {
        List<KycRow> rows = jdbc.query(
                "SELECT dd.id, dd.driver_id, dd.verification_status::TEXT AS prev_status " +
                "FROM public.driver_documents dd WHERE dd.id = ?",
                (rs, i) -> new KycRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getString("prev_status")
                ),
                documentId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("KYC document not found: " + documentId);
        }
        KycRow row = rows.getFirst();
        Instant now = Instant.now();

        jdbc.update(
                "UPDATE public.driver_documents SET verification_status = ?::public.kyc_status, " +
                "rejection_reason = ?, reviewed_by = ?, reviewed_at = ? WHERE id = ?",
                newStatus,
                "REJECTED".equals(newStatus) ? reason : null,
                adminUserId,
                Timestamp.from(now),
                documentId
        );

        long remainingPending = countWithParams(
                "SELECT COUNT(*) FROM public.driver_documents WHERE driver_id = ? AND verification_status = 'PENDING'",
                List.of(row.driverId())
        );
        long rejectedCount = countWithParams(
                "SELECT COUNT(*) FROM public.driver_documents WHERE driver_id = ? AND verification_status = 'REJECTED'",
                List.of(row.driverId())
        );
        String driverStatus = rejectedCount > 0 ? "REJECTED" : (remainingPending == 0 ? "APPROVED" : "PENDING");

        jdbc.update(
                "UPDATE public.driver_profiles " +
                        "SET kyc_status = ?::public.kyc_status, " +
                        "availability_status = CASE WHEN ? = 'APPROVED' THEN availability_status ELSE 'OFFLINE'::public.driver_availability END " +
                        "WHERE id = ?",
                driverStatus,
                driverStatus,
                row.driverId()
        );
        jdbc.update(
                "INSERT INTO public.driver_verifications (driver_id, document_id, previous_status, new_status, reason, reviewed_by, reviewed_at) " +
                "VALUES (?, ?, ?::public.kyc_status, ?::public.kyc_status, ?, ?, ?)",
                row.driverId(),
                documentId,
                row.previousStatus(),
                newStatus,
                reason,
                adminUserId,
                Timestamp.from(now)
        );
        recordAudit(adminUserId, "KYC_" + newStatus, "DRIVER_DOCUMENT", documentId, reason,
                Map.of("driverId", row.driverId().toString(), "driverKycStatus", driverStatus));

        return new KycDecisionResponse(documentId, row.driverId(), newStatus, driverStatus, reason, adminUserId, now);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceZoneDto> listServiceZones() {
        return jdbc.query(
                "SELECT id, code, name, city, state, center_latitude, center_longitude, radius_km, is_active " +
                "FROM public.service_zones ORDER BY city, name",
                (rs, i) -> new ServiceZoneDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("code"),
                        rs.getString("name"),
                        rs.getString("city"),
                        rs.getString("state"),
                        rs.getDouble("center_latitude"),
                        rs.getDouble("center_longitude"),
                        rs.getBigDecimal("radius_km"),
                        rs.getBoolean("is_active")
                )
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<VehicleCategoryDto> listVehicleCategories() {
        return jdbc.query(
                "SELECT id, code, display_name, description, max_payload_kg, cargo_length_ft, cargo_width_ft, cargo_height_ft, is_active " +
                "FROM public.vehicle_categories WHERE code IN ('MOTORCYCLE', 'SCOOTER', 'ELECTRIC_TWO_WHEELER') " +
                "ORDER BY sort_order, display_name",
                (rs, i) -> new VehicleCategoryDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("code"),
                        rs.getString("display_name"),
                        rs.getString("description"),
                        rs.getBigDecimal("max_payload_kg"),
                        rs.getBigDecimal("cargo_length_ft"),
                        rs.getBigDecimal("cargo_width_ft"),
                        rs.getBigDecimal("cargo_height_ft"),
                        rs.getBoolean("is_active")
                )
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SupportTicketDto> listSupportTickets(String status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        String normalizedStatus = hasText(status) && "WAITING_FOR_USER".equalsIgnoreCase(status.trim())
                ? "WAITING_USER" : hasText(status) ? status.trim().toUpperCase() : null;
        String where = normalizedStatus != null ? " WHERE t.status::TEXT = ? " : "";
        if (normalizedStatus != null) params.add(normalizedStatus);

        long total = countWithParams("SELECT COUNT(*) FROM public.support_tickets t " + where, params);
        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(safePage * safeSize);

        List<SupportTicketDto> items = jdbc.query(
                "SELECT t.id, t.ticket_number, t.requester_id, p.full_name AS requester_name, p.phone AS requester_phone, " +
                "CASE WHEN EXISTS (SELECT 1 FROM public.user_roles ur WHERE ur.user_id=t.requester_id AND ur.role='DRIVER') THEN 'DRIVER' " +
                "WHEN EXISTS (SELECT 1 FROM public.user_roles ur WHERE ur.user_id=t.requester_id AND ur.role='CUSTOMER') THEN 'CUSTOMER' ELSE 'UNKNOWN' END AS requester_role, " +
                "t.booking_id, b.booking_number, t.category, t.subject, t.priority::TEXT, " +
                "CASE WHEN t.status::TEXT='WAITING_USER' THEN 'WAITING_FOR_USER' ELSE t.status::TEXT END AS status, t.created_at " +
                "FROM public.support_tickets t JOIN public.profiles p ON p.id = t.requester_id " +
                "LEFT JOIN public.bookings b ON b.id=t.booking_id " + where +
                " ORDER BY t.created_at DESC LIMIT ? OFFSET ?",
                (rs, i) -> new SupportTicketDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("ticket_number"),
                        rs.getObject("requester_id", UUID.class),
                        rs.getString("requester_name"),
                        "DRIVER".equals(rs.getString("requester_role")) ? "DRIVER" : "CUSTOMER".equals(rs.getString("requester_role")) ? "CUSTOMER" : "UNKNOWN",
                        maskPhone(rs.getString("requester_phone")),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("booking_number"),
                        rs.getString("category"),
                        rs.getString("subject"),
                        rs.getString("priority"),
                        rs.getString("status"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                queryParams.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    private static String maskPhone(String phone) {
        if (phone == null || phone.length() < 4) return null;
        return "••••••" + phone.substring(phone.length() - 4);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DisputeDto> listDisputes(String status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        String where = hasText(status) ? " WHERE d.status = ? " : "";
        if (hasText(status)) params.add(status.trim().toUpperCase());

        long total = countWithParams("SELECT COUNT(*) FROM public.disputes d " + where, params);
        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(safePage * safeSize);

        List<DisputeDto> items = jdbc.query(
                "SELECT d.id, d.booking_id, b.booking_number, d.raised_by, d.reason_code, d.status, d.description, d.created_at " +
                "FROM public.disputes d JOIN public.bookings b ON b.id = d.booking_id " + where +
                " ORDER BY d.created_at DESC LIMIT ? OFFSET ?",
                (rs, i) -> new DisputeDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("booking_number"),
                        rs.getObject("raised_by", UUID.class),
                        rs.getString("reason_code"),
                        rs.getString("status"),
                        rs.getString("description"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                queryParams.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminNotificationDto> listNotifications(UUID adminUserId, boolean unreadOnly, int page, int size) {
        return listNotifications(adminUserId, unreadOnly, null, null, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminNotificationDto> listNotifications(
            UUID adminUserId, boolean unreadOnly, String category, String search, int page, int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE recipient_id = ? ");
        params.add(adminUserId);
        if (unreadOnly) {
            where.append(" AND is_read = FALSE ");
        }
        if (hasText(category) && !"ALL".equalsIgnoreCase(category.trim())) {
            String normalized = category.trim().toUpperCase(java.util.Locale.ROOT);
            // Match both canonical plural and legacy singular categories cleanly
            String legacyAlias = switch (normalized) {
                case "BOOKINGS" -> "BOOKING";
                case "PAYMENTS" -> "PAYMENT";
                case "SYSTEM_ALERTS" -> "SYSTEM";
                default -> normalized;
            };
            if (!legacyAlias.equals(normalized)) {
                where.append(" AND (UPPER(category) = ? OR UPPER(category) = ?) ");
                params.add(normalized);
                params.add(legacyAlias);
            } else {
                where.append(" AND UPPER(category) = ? ");
                params.add(normalized);
            }
        }
        if (hasText(search)) {
            String pattern = "%" + search.trim().toLowerCase(java.util.Locale.ROOT) + "%";
            where.append(" AND (LOWER(title) LIKE ? OR LOWER(body) LIKE ? OR LOWER(category) LIKE ?) ");
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }

        long total = countWithParams("SELECT COUNT(*) FROM public.notifications " + where, params);
        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(safePage * safeSize);

        boolean hasExtended = hasExtendedNotificationColumns();
        String selectSql = hasExtended
                ? "SELECT id, booking_id, channel, category, title, body, is_read, read_at, " +
                  "resource_type, resource_id, severity, action_url, event_key, created_at " +
                  "FROM public.notifications " + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?"
                : "SELECT id, booking_id, channel, category, title, body, is_read, read_at, created_at " +
                  "FROM public.notifications " + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?";

        List<AdminNotificationDto> items = jdbc.query(
                selectSql,
                (rs, i) -> new AdminNotificationDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("channel"),
                        rs.getString("category"),
                        rs.getString("title"),
                        rs.getString("body"),
                        rs.getBoolean("is_read"),
                        toInstant(rs.getTimestamp("read_at")),
                        toInstant(rs.getTimestamp("created_at")),
                        rs.getObject("booking_id", UUID.class),
                        hasExtended ? rs.getString("resource_type") : null,
                        hasExtended ? rs.getObject("resource_id", UUID.class) : null,
                        hasExtended ? rs.getString("severity") : "INFO",
                        hasExtended ? rs.getString("action_url") : null,
                        hasExtended ? rs.getString("event_key") : null
                ),
                queryParams.toArray()
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUnreadCountDto countUnreadNotifications(UUID adminUserId) {
        long count = countWithParams(
                "SELECT COUNT(*) FROM public.notifications WHERE recipient_id = ? AND is_read = FALSE",
                List.of(adminUserId)
        );
        return new AdminUnreadCountDto(count);
    }

    @Override
    @Transactional
    public void markNotificationRead(UUID notificationId, UUID adminUserId) {
        int updated = jdbc.update(
                "UPDATE public.notifications SET is_read = TRUE, read_at = COALESCE(read_at, NOW()) WHERE id = ? AND recipient_id = ?",
                notificationId, adminUserId
        );
        if (updated == 0) {
            throw new ResourceNotFoundException("Notification not found: " + notificationId);
        }
    }

    @Override
    @Transactional
    public AdminMarkAllReadDto markAllNotificationsRead(UUID adminUserId) {
        int updated = jdbc.update(
                "UPDATE public.notifications SET is_read = TRUE, read_at = COALESCE(read_at, NOW()) " +
                "WHERE recipient_id = ? AND is_read = FALSE",
                adminUserId
        );
        return new AdminMarkAllReadDto(updated);
    }

    private boolean hasExtendedNotificationColumns() {
        try {
            Boolean exists = jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM information_schema.columns " +
                    "WHERE table_schema = 'public' AND table_name = 'notifications' AND column_name = 'event_key')",
                    Boolean.class
            );
            return Boolean.TRUE.equals(exists);
        } catch (Exception ex) {
            return false;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AuditLogDto> listAuditLogs(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        long total = count("SELECT COUNT(*) FROM public.admin_audit_logs");
        List<AuditLogDto> items = jdbc.query(
                "SELECT id, admin_user_id, action, resource_type, resource_id, reason, metadata::TEXT AS metadata_json, created_at " +
                "FROM public.admin_audit_logs ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, i) -> new AuditLogDto(
                        rs.getObject("id", UUID.class),
                        rs.getObject("admin_user_id", UUID.class),
                        rs.getString("action"),
                        rs.getString("resource_type"),
                        rs.getObject("resource_id", UUID.class),
                        rs.getString("reason"),
                        parseMetadata(rs.getString("metadata_json")),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                safeSize, safePage * safeSize
        );
        return buildPage(items, safePage, safeSize, total);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SystemSettingDto> listSettings() {
        return jdbc.query(
                "SELECT setting_key, setting_value::TEXT, description, is_public, updated_at FROM public.system_settings ORDER BY setting_key",
                (rs, i) -> new SystemSettingDto(
                        rs.getString("setting_key"),
                        rs.getString("setting_value"),
                        rs.getString("description"),
                        rs.getBoolean("is_public"),
                        toInstant(rs.getTimestamp("updated_at"))
                )
        );
    }

    private void recordAudit(UUID adminUserId, String action, String resourceType, UUID resourceId, String reason, Map<String, Object> metadata) {
        String metadataJson;
        try {
            metadataJson = objectMapper.writeValueAsString(metadata != null ? metadata : Collections.emptyMap());
        } catch (JsonProcessingException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "AUDIT_SERIALIZATION_ERROR", "Failed to serialize audit metadata.");
        }
        jdbc.update(
                "INSERT INTO public.admin_audit_logs (admin_user_id, action, resource_type, resource_id, reason, metadata) " +
                "VALUES (?, ?, ?, ?, ?, ?::JSONB)",
                adminUserId, action, resourceType, resourceId, reason, metadataJson
        );
    }

    private Map<String, Object> parseMetadata(String json) {
        if (!hasText(json)) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException ex) {
            return Collections.emptyMap();
        }
    }

    private String bookingSelectSql(String whereClause) {
        return "SELECT b.id, b.booking_number, b.customer_id, cp_p.full_name AS customer_name, " +
                "b.driver_id, dp_p.full_name AS driver_name, vc.display_name AS vehicle_category, " +
                "b.status::TEXT, b.quoted_amount_inr, b.final_amount_inr, " +
                "(SELECT pay.status::TEXT FROM public.payments pay WHERE pay.booking_id = b.id ORDER BY pay.created_at DESC LIMIT 1) AS payment_status, " +
                "b.created_at " +
                "FROM public.bookings b " +
                "JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                "JOIN public.profiles cp_p ON cp_p.id = cp.user_id " +
                "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " +
                "LEFT JOIN public.driver_profiles dp ON dp.id = b.driver_id " +
                "LEFT JOIN public.profiles dp_p ON dp_p.id = dp.user_id " + whereClause;
    }

    private BookingSummaryDto mapBookingSummary(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
        return new BookingSummaryDto(
                rs.getObject("id", UUID.class),
                rs.getString("booking_number"),
                rs.getObject("customer_id", UUID.class),
                rs.getString("customer_name"),
                rs.getObject("driver_id", UUID.class),
                rs.getString("driver_name"),
                rs.getString("vehicle_category"),
                rs.getString("status"),
                rs.getBigDecimal("quoted_amount_inr"),
                rs.getBigDecimal("final_amount_inr"),
                rs.getString("payment_status"),
                toInstant(rs.getTimestamp("created_at"))
        );
    }

    private DriverDocumentDto mapDriverDoc(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
        return new DriverDocumentDto(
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
        );
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value != null ? value : 0L;
    }

    private long countWithParams(String sql, List<Object> params) {
        Long value = jdbc.queryForObject(sql, Long.class, params.toArray());
        return value != null ? value : 0L;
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
        return new PageResponse<>(
                items,
                page,
                size,
                total,
                totalPages,
                page + 1 < totalPages,
                page > 0
        );
    }

    private record KycRow(UUID documentId, UUID driverId, String previousStatus) {
    }
}
