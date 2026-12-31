package com.logistics.platform.driver.service;

import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.ApplyDriverRequest;
import com.logistics.platform.driver.dto.DriverBankDetailsDto;
import com.logistics.platform.driver.dto.DriverPortalProfileResponse;
import com.logistics.platform.driver.dto.DriverReviewDto;
import com.logistics.platform.driver.dto.UpdateBankDetailsRequest;
import com.logistics.platform.driver.dto.UpdateDriverPortalAvailabilityRequest;
import com.logistics.platform.driver.dto.UpdateDriverPortalProfileRequest;
import com.logistics.platform.driver.dto.UpdateServiceAreasRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Array;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * PostgreSQL-backed driver partner profile, availability, service-area, bank-account,
 * and reviews service aligned with {@code driver_profiles}, {@code driver_bank_accounts},
 * {@code bookings}, and {@code reviews}.
 */
public class PostgresDriverProfileService implements DriverProfileService {

    private static final String DEFAULT_LANGUAGE = "English / Kannada";
    private static final String SUPPORTED_CITY = "Bengaluru";
    private static final String ACTIVE_TRIP_STATUSES_SQL =
            "('" + BookingStatus.DRIVER_ASSIGNED.name() + "', '"
                    + BookingStatus.DRIVER_ARRIVED_PICKUP.name() + "', '"
                    + BookingStatus.LOADING.name() + "', '"
                    + BookingStatus.IN_TRANSIT.name() + "', '"
                    + BookingStatus.ARRIVED_DROP.name() + "')";

    private static final Set<String> ALLOWED_AVAILABILITY = Set.of("OFFLINE", "ONLINE", "ON_TRIP");

    private final JdbcTemplate jdbc;

    public PostgresDriverProfileService(DataSource dataSource) {
        this(new JdbcTemplate(dataSource));
    }

    public PostgresDriverProfileService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public DriverPortalProfileResponse applyAsDriver(UUID authenticatedUserId, ApplyDriverRequest request) {
        if (!request.twoWheelerOnlyAccepted()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "TWO_WHEELER_DECLARATION_REQUIRED",
                    "Confirm you operate a two-wheeler delivery vehicle (max 50 kg payload)."
            );
        }

        String fullName = trimToNull(request.fullName());
        String phone = trimToNull(request.phoneE164());
        String operatingCity = trimToNull(request.operatingCity());
        String preferredLanguage = trimToNull(request.preferredLanguage());

        if (fullName == null || fullName.length() < 2) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FULL_NAME", "Full name must be at least 2 characters.");
        }
        if (phone == null || !phone.matches("^\\+91[6-9]\\d{9}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "Phone number must be in Indian E.164 format (+91XXXXXXXXXX).");
        }
        if (operatingCity == null || !SUPPORTED_CITY.equalsIgnoreCase(operatingCity)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_CITY", "Operating city must be Bengaluru.");
        }

        List<String> normalizedZones = request.serviceAreas() != null && !request.serviceAreas().isEmpty()
                ? normalizeServiceZones(request.serviceAreas())
                : List.of();

        List<String> accountStatuses = jdbc.query(
                "SELECT account_status::TEXT FROM public.profiles WHERE id = ? FOR UPDATE",
                (rs, i) -> rs.getString(1),
                authenticatedUserId
        );
        if (accountStatuses.isEmpty()) {
            throw new ResourceNotFoundException("User profile not found for authenticated user.");
        }
        if (!"ACTIVE".equals(accountStatuses.getFirst())) {
            throw new ForbiddenException("Account must be ACTIVE before applying as a driver.");
        }

        try {
            jdbc.update(
                    "UPDATE public.profiles SET full_name = ?, phone = ? WHERE id = ?",
                    fullName,
                    phone,
                    authenticatedUserId
            );
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "PHONE_ALREADY_IN_USE",
                    "Phone number is already registered to another account."
            );
        }

        List<UUID> existingDriverIds = jdbc.query(
                "SELECT id FROM public.driver_profiles WHERE user_id = ? FOR UPDATE",
                (rs, i) -> rs.getObject("id", UUID.class),
                authenticatedUserId
        );

        String zonesCsv = String.join(",", normalizedZones);
        if (existingDriverIds.isEmpty()) {
            jdbc.update(
                    "INSERT INTO public.driver_profiles (" +
                            "user_id, operating_city, preferred_language, kyc_status, availability_status, " +
                            "service_areas, service_radius_km, is_active, cash_due_inr, cash_due_limit_inr, cash_jobs_blocked" +
                            ") VALUES (?, ?, COALESCE(?, ?), 'NOT_SUBMITTED'::public.kyc_status, 'OFFLINE'::public.driver_availability, " +
                            "COALESCE(string_to_array(NULLIF(?, ''), ','), '{}'::text[]), 5, TRUE, 0.00, 1500.00, FALSE)",
                    authenticatedUserId,
                    SUPPORTED_CITY,
                    preferredLanguage,
                    DEFAULT_LANGUAGE,
                    zonesCsv
            );
        } else {
            jdbc.update(
                    "UPDATE public.driver_profiles " +
                            "SET operating_city = ?, " +
                            "preferred_language = COALESCE(?, preferred_language, ?), " +
                            "service_areas = CASE " +
                            "    WHEN cardinality(service_areas) = 0 AND NULLIF(?, '') IS NOT NULL " +
                            "    THEN string_to_array(?, ',') " +
                            "    ELSE service_areas " +
                            "END " +
                            "WHERE id = ?",
                    SUPPORTED_CITY,
                    preferredLanguage,
                    DEFAULT_LANGUAGE,
                    zonesCsv,
                    zonesCsv,
                    existingDriverIds.getFirst()
            );
        }

        jdbc.update(
                "INSERT INTO public.user_roles (user_id, role, assigned_by) " +
                        "VALUES (?, 'DRIVER'::public.app_role, ?) " +
                        "ON CONFLICT (user_id, role) DO NOTHING",
                authenticatedUserId,
                authenticatedUserId
        );

        return loadProfileByUserId(authenticatedUserId);
    }

    @Override
    @Transactional
    public DriverPortalProfileResponse getProfile(UUID authenticatedUserId) {
        DriverPortalProfileResponse profile = loadProfileByUserId(authenticatedUserId);
        if (!"APPROVED".equals(profile.kycStatus()) && "ONLINE".equals(profile.availabilityStatus())) {
            jdbc.update(
                    "UPDATE public.driver_profiles " +
                            "SET availability_status = 'OFFLINE'::public.driver_availability " +
                            "WHERE id = ?",
                    profile.id()
            );
            return new DriverPortalProfileResponse(
                    profile.id(),
                    profile.profileId(),
                    profile.fullName(),
                    profile.email(),
                    profile.phoneE164(),
                    profile.emergencyContact(),
                    profile.operatingCity(),
                    profile.preferredLanguage(),
                    profile.role(),
                    profile.accountStatus(),
                    profile.kycStatus(),
                    profile.licenseNumber(),
                    profile.licenseExpiryDate(),
                    "OFFLINE",
                    profile.ratingAvg(),
                    profile.completedTripsCount(),
                    profile.serviceAreas(),
                    profile.serviceRadiusKm(),
                    profile.cashDueInr(),
                    profile.cashDueLimitInr(),
                    profile.cashJobsBlocked(),
                    profile.bankDetails()
            );
        }
        return profile;
    }

    @Override
    @Transactional
    public DriverPortalProfileResponse updateProfile(UUID authenticatedUserId, UpdateDriverPortalProfileRequest request) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);

        String fullName = trimToNull(request.fullName());
        String phone = trimToNull(request.phoneE164());
        String emergencyContact = trimToNull(request.emergencyContact());
        String operatingCity = trimToNull(request.operatingCity());
        String preferredLanguage = trimToNull(request.preferredLanguage());

        if (fullName == null || fullName.length() < 2) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FULL_NAME", "Full name must be at least 2 characters.");
        }
        if (phone == null || !phone.matches("^\\+91[6-9]\\d{9}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "Phone number must be in Indian E.164 format (+91XXXXXXXXXX).");
        }
        if (emergencyContact != null) {
            if (!emergencyContact.matches("^\\+91[6-9]\\d{9}$")) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EMERGENCY_CONTACT", "Emergency contact must be in Indian E.164 format (+91XXXXXXXXXX).");
            }
            if (emergencyContact.equals(phone)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EMERGENCY_CONTACT", "Emergency contact must differ from primary phone number.");
            }
        }
        if (operatingCity == null || !SUPPORTED_CITY.equalsIgnoreCase(operatingCity)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_CITY", "Operating city must be Bengaluru.");
        }

        try {
            jdbc.update(
                    "UPDATE public.profiles SET full_name = ?, phone = ? WHERE id = ?",
                    fullName,
                    phone,
                    authenticatedUserId
            );
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "PHONE_ALREADY_IN_USE",
                    "Phone number is already registered to another account."
            );
        }

        jdbc.update(
                "UPDATE public.driver_profiles " +
                        "SET emergency_contact = ?, operating_city = ?, preferred_language = COALESCE(?, preferred_language, ?) " +
                        "WHERE id = ?",
                emergencyContact,
                SUPPORTED_CITY,
                preferredLanguage,
                DEFAULT_LANGUAGE,
                driverId
        );

        return loadProfileByUserId(authenticatedUserId);
    }

    @Override
    @Transactional
    public DriverPortalProfileResponse updateAvailability(UUID authenticatedUserId, UpdateDriverPortalAvailabilityRequest request) {
        String targetStatus = request.availabilityStatus() != null
                ? request.availabilityStatus().trim().toUpperCase(Locale.ROOT)
                : "";
        if (!ALLOWED_AVAILABILITY.contains(targetStatus)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_AVAILABILITY_STATUS",
                    "Availability status must be OFFLINE, ONLINE, or ON_TRIP."
            );
        }

        List<DriverAvailabilityRow> rows = jdbc.query(
                "SELECT id, kyc_status::TEXT AS kyc_status, availability_status::TEXT AS availability_status " +
                        "FROM public.driver_profiles WHERE user_id = ? FOR UPDATE",
                (rs, i) -> new DriverAvailabilityRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("kyc_status"),
                        rs.getString("availability_status")
                ),
                authenticatedUserId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Driver profile not found for authenticated user.");
        }
        DriverAvailabilityRow current = rows.getFirst();

        Long activeBookingsObj = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.bookings WHERE driver_id = ? AND status IN " + ACTIVE_TRIP_STATUSES_SQL,
                Long.class,
                current.driverId()
        );
        long activeBookings = activeBookingsObj != null ? activeBookingsObj : 0L;

        if ("OFFLINE".equals(targetStatus) && activeBookings > 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "ACTIVE_TRIP_IN_PROGRESS",
                    "Cannot go OFFLINE while an active trip is in progress."
            );
        }
        if ("ONLINE".equals(targetStatus)) {
            if (!"APPROVED".equals(current.kycStatus())) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "KYC_NOT_APPROVED",
                        "KYC verification must be APPROVED before going ONLINE."
                );
            }
            if (activeBookings > 0) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "ACTIVE_TRIP_IN_PROGRESS",
                        "Cannot switch to ONLINE while an active trip is in progress."
                );
            }
        }
        if ("ON_TRIP".equals(targetStatus) && activeBookings == 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_AVAILABILITY_TRANSITION",
                    "Cannot set availability to ON_TRIP without an active assigned booking."
            );
        }

        jdbc.update(
                "UPDATE public.driver_profiles SET availability_status = ?::public.driver_availability WHERE id = ?",
                targetStatus,
                current.driverId()
        );
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "driver:availability:" + current.driverId() + ":" + targetStatus + ":" + System.currentTimeMillis(),
                        "DRIVER_AVAILABILITY_CHANGED",
                        com.logistics.platform.events.AdminEventCategory.DRIVERS,
                        authenticatedUserId,
                        "DRIVER",
                        null,
                        "DRIVER",
                        current.driverId(),
                        "Driver Status: " + targetStatus,
                        "Driver " + current.driverId() + " changed availability from " + current.availabilityStatus() + " to " + targetStatus + ".",
                        "/super-admin/drivers",
                        java.util.Map.of("driverId", current.driverId().toString(), "from", current.availabilityStatus(), "to", targetStatus)
                )
        );

        if ("ONLINE".equals(targetStatus)) {
            jdbc.update(
                    "UPDATE public.vehicles SET is_available = TRUE " +
                    "WHERE driver_id = ? AND compliance_status = 'APPROVED'::public.kyc_status " +
                    "  AND is_active = TRUE AND is_available = FALSE " +
                    "  AND NOT EXISTS (" +
                    "      SELECT 1 FROM public.bookings b " +
                    "      WHERE b.vehicle_id = public.vehicles.id " +
                    "        AND b.status IN " + ACTIVE_TRIP_STATUSES_SQL +
                    "  )",
                    current.driverId()
            );
        }

        return loadProfileByUserId(authenticatedUserId);
    }

    @Override
    @Transactional
    public DriverPortalProfileResponse updateServiceAreas(UUID authenticatedUserId, UpdateServiceAreasRequest request) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);

        if (request.serviceRadiusKm() == null || request.serviceRadiusKm() < 1 || request.serviceRadiusKm() > 30) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_SERVICE_RADIUS",
                    "Service radius must be between 1 and 30 km."
            );
        }

        List<String> normalizedZones = normalizeServiceZones(request.serviceAreas());
        if (normalizedZones.isEmpty()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_SERVICE_AREAS",
                    "Select at least one valid Bengaluru service zone."
            );
        }

        jdbc.update(
                "UPDATE public.driver_profiles " +
                        "SET service_areas = COALESCE(string_to_array(NULLIF(?, ''), ','), '{}'::text[]), " +
                        "service_radius_km = ? " +
                        "WHERE id = ?",
                String.join(",", normalizedZones),
                request.serviceRadiusKm(),
                driverId
        );

        return loadProfileByUserId(authenticatedUserId);
    }

    @Override
    @Transactional
    public DriverPortalProfileResponse updateBankDetails(UUID authenticatedUserId, UpdateBankDetailsRequest request) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);

        String holderName = trimToNull(request.accountHolderName());
        String bankName = trimToNull(request.bankName());
        String maskedAccount = maskAccountNumber(request.accountNumberMasked());
        String ifscCode = trimToNull(request.ifscCode());
        String upiId = trimToNull(request.upiId());

        if (holderName == null || bankName == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_BANK_DETAILS", "Account holder name and bank name are required.");
        }
        if (ifscCode == null || !ifscCode.matches("^[A-Z]{4}0[A-Z0-9]{6}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IFSC", "Enter a valid 11-character uppercase IFSC code.");
        }
        if (upiId != null && !upiId.matches("^[a-zA-Z0-9._-]{2,}@[a-zA-Z]{2,}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_UPI_ID", "Enter a valid UPI ID.");
        }

        jdbc.update(
                "INSERT INTO public.driver_bank_accounts (" +
                        "driver_id, account_holder_name, bank_name, account_number_masked, ifsc_code, upi_id, verification_status" +
                        ") VALUES (?, ?, ?, ?, ?, ?, 'PENDING'::public.kyc_status) " +
                        "ON CONFLICT (driver_id) DO UPDATE SET " +
                        "account_holder_name = EXCLUDED.account_holder_name, " +
                        "bank_name = EXCLUDED.bank_name, " +
                        "account_number_masked = EXCLUDED.account_number_masked, " +
                        "ifsc_code = EXCLUDED.ifsc_code, " +
                        "upi_id = EXCLUDED.upi_id, " +
                        "verification_status = 'PENDING'::public.kyc_status, " +
                        "rejection_reason = NULL, reviewed_by = NULL, reviewed_at = NULL",
                driverId,
                holderName,
                bankName,
                maskedAccount,
                ifscCode,
                upiId
        );
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "bank:updated:" + driverId + ":" + System.currentTimeMillis(),
                        "BANK_ACCOUNT_SUBMITTED",
                        com.logistics.platform.events.AdminEventCategory.PAYOUTS,
                        authenticatedUserId,
                        "DRIVER",
                        null,
                        "BANK_ACCOUNT",
                        driverId,
                        "Bank Account Resubmitted for Review",
                        "Driver " + driverId + " updated bank details (" + maskedAccount + ", " + ifscCode + ") — pending verification.",
                        "/super-admin/payouts",
                        java.util.Map.of("driverId", driverId.toString(), "bankName", bankName)
                )
        );

        return loadProfileByUserId(authenticatedUserId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DriverReviewDto> getReviews(UUID authenticatedUserId) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);

        return jdbc.query(
                "SELECT r.id, b.booking_number, r.rating, r.comment, r.created_at " +
                        "FROM public.reviews r " +
                        "JOIN public.bookings b ON b.id = r.booking_id " +
                        "WHERE r.driver_id = ? " +
                        "ORDER BY r.created_at DESC",
                (rs, i) -> new DriverReviewDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("booking_number"),
                        rs.getInt("rating"),
                        rs.getString("comment"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                driverId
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

    private DriverPortalProfileResponse loadProfileByUserId(UUID userId) {
        List<DriverPortalProfileResponse> rows = jdbc.query(
                "SELECT dp.id AS driver_id, " +
                        "dp.user_id AS profile_id, " +
                        "p.full_name, " +
                        "p.email, " +
                        "p.phone AS phone_e164, " +
                        "dp.emergency_contact, " +
                        "dp.operating_city, " +
                        "dp.preferred_language, " +
                        "COALESCE((" +
                        "    SELECT ur.role::TEXT " +
                        "    FROM public.user_roles ur " +
                        "    WHERE ur.user_id = p.id " +
                        "    ORDER BY CASE ur.role " +
                        "        WHEN 'SUPER_ADMIN'::public.app_role THEN 1 " +
                        "        WHEN 'DRIVER'::public.app_role THEN 2 " +
                        "        ELSE 3 " +
                        "    END " +
                        "    LIMIT 1" +
                        "), 'DRIVER') AS role, " +
                        "p.account_status::TEXT AS account_status, " +
                        "dp.kyc_status::TEXT AS kyc_status, " +
                        "dp.license_number, " +
                        "dp.license_expiry_date, " +
                        "dp.availability_status::TEXT AS availability_status, " +
                        "dp.rating_avg, " +
                        "dp.completed_trips_count, " +
                        "dp.service_areas, " +
                        "dp.service_radius_km, " +
                        "dp.cash_due_inr, " +
                        "dp.cash_due_limit_inr, " +
                        "dp.cash_jobs_blocked, " +
                        "dba.account_holder_name AS bank_account_holder_name, " +
                        "dba.bank_name AS bank_name, " +
                        "dba.account_number_masked AS bank_account_number_masked, " +
                        "dba.ifsc_code AS bank_ifsc_code, " +
                        "dba.upi_id AS bank_upi_id, " +
                        "dba.verification_status::TEXT AS bank_verification_status, " +
                        "dba.rejection_reason AS bank_rejection_reason, dba.reviewed_at AS bank_reviewed_at " +
                        "FROM public.driver_profiles dp " +
                        "JOIN public.profiles p ON p.id = dp.user_id " +
                        "LEFT JOIN public.driver_bank_accounts dba ON dba.driver_id = dp.id " +
                        "WHERE dp.user_id = ?",
                this::mapDriverProfile,
                userId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Driver profile not found for authenticated user.");
        }
        return rows.getFirst();
    }

    private DriverPortalProfileResponse mapDriverProfile(ResultSet rs, int rowNum) throws SQLException {
        String bankHolder = rs.getString("bank_account_holder_name");
        DriverBankDetailsDto bankDetails = bankHolder != null
                ? new DriverBankDetailsDto(
                        bankHolder,
                        rs.getString("bank_name"),
                        rs.getString("bank_account_number_masked"),
                        rs.getString("bank_ifsc_code"),
                        rs.getString("bank_upi_id"),
                        rs.getString("bank_verification_status"),
                        rs.getString("bank_rejection_reason"),
                        toInstant(rs.getTimestamp("bank_reviewed_at"))
                )
                : null;

        Date licenseExpiry = rs.getDate("license_expiry_date");
        BigDecimal ratingAvg = rs.getBigDecimal("rating_avg");
        BigDecimal cashDueInr = rs.getBigDecimal("cash_due_inr");
        BigDecimal cashDueLimitInr = rs.getBigDecimal("cash_due_limit_inr");
        Integer completedTrips = (Integer) rs.getObject("completed_trips_count");
        Integer serviceRadiusKm = (Integer) rs.getObject("service_radius_km");
        Boolean cashJobsBlocked = (Boolean) rs.getObject("cash_jobs_blocked");

        return new DriverPortalProfileResponse(
                rs.getObject("driver_id", UUID.class),
                rs.getObject("profile_id", UUID.class),
                rs.getString("full_name"),
                rs.getString("email"),
                rs.getString("phone_e164"),
                rs.getString("emergency_contact"),
                rs.getString("operating_city"),
                rs.getString("preferred_language"),
                rs.getString("role"),
                rs.getString("account_status"),
                rs.getString("kyc_status"),
                rs.getString("license_number"),
                licenseExpiry != null ? licenseExpiry.toLocalDate() : null,
                rs.getString("availability_status"),
                ratingAvg != null ? ratingAvg : BigDecimal.ZERO,
                completedTrips != null ? completedTrips : 0,
                extractServiceAreas(rs.getArray("service_areas")),
                serviceRadiusKm != null ? serviceRadiusKm : 5,
                cashDueInr != null ? cashDueInr : BigDecimal.ZERO,
                cashDueLimitInr != null ? cashDueLimitInr : new BigDecimal("1500.00"),
                Boolean.TRUE.equals(cashJobsBlocked),
                bankDetails
        );
    }

    private static List<String> extractServiceAreas(Array sqlArray) throws SQLException {
        if (sqlArray == null) {
            return List.of();
        }
        Object raw = sqlArray.getArray();
        if (raw instanceof String[] strings) {
            return List.of(strings);
        }
        if (raw instanceof Object[] objects) {
            List<String> list = new ArrayList<>(objects.length);
            for (Object item : objects) {
                if (item != null) {
                    list.add(item.toString());
                }
            }
            return List.copyOf(list);
        }
        return List.of();
    }

    private static List<String> normalizeServiceZones(List<String> rawZones) {
        if (rawZones == null || rawZones.isEmpty()) {
            return List.of();
        }
        Set<String> canonical = new LinkedHashSet<>();
        for (String zone : rawZones) {
            if (zone == null || zone.isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SERVICE_AREA", "Service area cannot be blank.");
            }
            String trimmed = zone.trim();
            String matched = UpdateServiceAreasRequest.BENGALURU_ZONES.stream()
                    .filter(allowed -> allowed.equalsIgnoreCase(trimmed))
                    .findFirst()
                    .orElseThrow(() -> new ApiException(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_SERVICE_AREA",
                            "Unsupported service area '" + trimmed + "'. Only Bengaluru delivery zones are supported."
                    ));
            canonical.add(matched);
        }
        return List.copyOf(canonical);
    }

    private static String maskAccountNumber(String rawOrMasked) {
        String compact = rawOrMasked == null ? "" : rawOrMasked.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (compact.matches("^[X*]{4,14}\\d{4}$")) {
            return compact.replace('*', 'X');
        }
        if (compact.matches("^\\d{9,18}$")) {
            int prefixLen = Math.max(4, compact.length() - 4);
            return "X".repeat(prefixLen) + compact.substring(compact.length() - 4);
        }
        throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_BANK_ACCOUNT",
                "Account number must be a valid 9-18 digit or masked account number."
        );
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

    private record DriverAvailabilityRow(UUID driverId, String kycStatus, String availabilityStatus) {
    }
}
