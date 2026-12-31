package com.logistics.platform.vehicle.service;

import com.logistics.platform.common.constants.TwoWheelerCategory;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.vehicle.dto.SaveVehicleRequest;
import com.logistics.platform.vehicle.dto.TwoWheelerVehicleResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * PostgreSQL-backed two-wheeler vehicle registration and profile service.
 * Enforces {@link TwoWheelerCategory} rules, 50.00 kg max payload, driver ownership,
 * and automatic compliance reset to {@code PENDING} when registration plate changes.
 */
public class PostgresTwoWheelerVehicleService implements TwoWheelerVehicleService {

    public static final String TWO_WHEELER_CATEGORY = "TWO_WHEELER";
    private static final BigDecimal MIN_PAYLOAD_KG = new BigDecimal("1.00");
    private static final String REG_NUMBER_REGEX = "^[A-Z]{2}[0-9]{1,2}[A-Z]{1,3}[0-9]{1,4}$";

    private final JdbcTemplate jdbc;

    public PostgresTwoWheelerVehicleService(DataSource dataSource) {
        this(new JdbcTemplate(dataSource));
    }

    public PostgresTwoWheelerVehicleService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public TwoWheelerVehicleResponse getDriverVehicle(UUID authenticatedUserId) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        List<TwoWheelerVehicleResponse> vehicles = jdbc.query(
                vehicleSelectSql("WHERE v.driver_id = ?") + " ORDER BY v.is_active DESC, v.created_at DESC LIMIT 1",
                this::mapVehicle,
                driverId
        );
        return vehicles.isEmpty() ? null : vehicles.getFirst();
    }

    @Override
    @Transactional
    public TwoWheelerVehicleResponse registerVehicle(UUID authenticatedUserId, SaveVehicleRequest request) {
        ValidatedVehicleInput input = validateInput(request);
        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        UUID categoryId = resolveCategoryId(input.twoWheelerType().name());

        UUID vehicleId;
        try {
            vehicleId = jdbc.queryForObject(
                    "INSERT INTO public.vehicles (" +
                            "driver_id, category_id, registration_number, make, model, " +
                            "payload_capacity_kg, length_ft, width_ft, height_ft, " +
                            "insurance_policy_number, insurance_expiry_date, " +
                            "compliance_status, is_available, is_active" +
                            ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING'::public.kyc_status, FALSE, ?) " +
                            "RETURNING id",
                    UUID.class,
                    driverId,
                    categoryId,
                    input.registrationNumber(),
                    input.make(),
                    input.model(),
                    input.payloadCapacityKg(),
                    input.lengthFt(),
                    input.widthFt(),
                    input.heightFt(),
                    input.insurancePolicyNumber(),
                    Date.valueOf(input.insuranceExpiryDate()),
                    input.isActive()
            );
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "VEHICLE_REGISTRATION_EXISTS",
                    "A vehicle with registration number " + input.registrationNumber() + " is already registered."
            );
        }
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "vehicle:registered:" + vehicleId,
                        "VEHICLE_REGISTERED",
                        com.logistics.platform.events.AdminEventCategory.VEHICLES,
                        authenticatedUserId,
                        "DRIVER",
                        null,
                        "VEHICLE",
                        vehicleId,
                        "New Vehicle Registered — " + input.registrationNumber(),
                        "Driver " + driverId + " registered " + input.make() + " " + input.model() + " (" + input.registrationNumber() + ") for compliance review.",
                        "/super-admin/vehicles",
                        java.util.Map.of("vehicleId", vehicleId.toString(), "registrationNumber", input.registrationNumber())
                )
        );

        return loadVehicleById(vehicleId);
    }

    @Override
    @Transactional
    public TwoWheelerVehicleResponse updateVehicle(UUID authenticatedUserId, UUID vehicleId, SaveVehicleRequest request) {
        ValidatedVehicleInput input = validateInput(request);
        UUID driverId = resolveDriverProfileId(authenticatedUserId);

        List<ExistingVehicleRow> existingRows = jdbc.query(
                "SELECT id, driver_id, registration_number, compliance_status::TEXT AS compliance_status " +
                        "FROM public.vehicles WHERE id = ? FOR UPDATE",
                (rs, i) -> new ExistingVehicleRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getString("registration_number"),
                        rs.getString("compliance_status")
                ),
                vehicleId
        );
        if (existingRows.isEmpty()) {
            throw new ResourceNotFoundException("Vehicle not found: " + vehicleId);
        }
        ExistingVehicleRow existing = existingRows.getFirst();
        if (!driverId.equals(existing.driverId())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "VEHICLE_OWNERSHIP_FORBIDDEN",
                    "You do not have permission to update another driver's vehicle."
            );
        }

        UUID categoryId = resolveCategoryId(input.twoWheelerType().name());
        boolean registrationChanged = !input.registrationNumber().equalsIgnoreCase(existing.registrationNumber());
        String nextComplianceStatus = registrationChanged
                ? "PENDING"
                : existing.complianceStatus();

        try {
            jdbc.update(
                    "UPDATE public.vehicles SET " +
                            "category_id = ?, registration_number = ?, make = ?, model = ?, " +
                            "payload_capacity_kg = ?, length_ft = ?, width_ft = ?, height_ft = ?, " +
                            "insurance_policy_number = ?, insurance_expiry_date = ?, " +
                            "compliance_status = ?::public.kyc_status, " +
                            "compliance_reviewed_at = CASE WHEN ? THEN NULL ELSE compliance_reviewed_at END, " +
                            "compliance_reviewed_by = CASE WHEN ? THEN NULL ELSE compliance_reviewed_by END, " +
                            "compliance_rejection_reason = CASE WHEN ? THEN NULL ELSE compliance_rejection_reason END, " +
                            "is_available = CASE WHEN ? THEN FALSE ELSE is_available END, is_active = ? " +
                            "WHERE id = ? AND driver_id = ?",
                    categoryId,
                    input.registrationNumber(),
                    input.make(),
                    input.model(),
                    input.payloadCapacityKg(),
                    input.lengthFt(),
                    input.widthFt(),
                    input.heightFt(),
                    input.insurancePolicyNumber(),
                    Date.valueOf(input.insuranceExpiryDate()),
                    nextComplianceStatus,
                    registrationChanged,
                    registrationChanged,
                    registrationChanged,
                    registrationChanged,
                    input.isActive(),
                    vehicleId,
                    driverId
            );
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "VEHICLE_REGISTRATION_EXISTS",
                    "A vehicle with registration number " + input.registrationNumber() + " is already registered."
            );
        }
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "vehicle:updated:" + vehicleId + ":" + System.currentTimeMillis(),
                        "VEHICLE_UPDATED",
                        com.logistics.platform.events.AdminEventCategory.VEHICLES,
                        authenticatedUserId,
                        "DRIVER",
                        null,
                        "VEHICLE",
                        vehicleId,
                        "Vehicle Updated — " + input.registrationNumber(),
                        "Driver " + driverId + " updated vehicle " + input.registrationNumber() + (registrationChanged ? " (re-queued for compliance review)." : "."),
                        "/super-admin/vehicles",
                        java.util.Map.of("vehicleId", vehicleId.toString(), "registrationChanged", registrationChanged)
                )
        );

        return loadVehicleById(vehicleId);
    }

    public static void validateTwoWheelerRequest(SaveVehicleRequest request) {
        if (request.category() != null && !request.category().isBlank()
                && !TWO_WHEELER_CATEGORY.equalsIgnoreCase(request.category().trim())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    TwoWheelerCategory.ERROR_CODE,
                    TwoWheelerCategory.ERROR_MESSAGE
            );
        }
        TwoWheelerCategory.requireAllowed(request.twoWheelerType());

        if (request.payloadCapacityKg() == null
                || request.payloadCapacityKg().compareTo(MIN_PAYLOAD_KG) < 0
                || request.payloadCapacityKg().compareTo(TwoWheelerCategory.MAX_PAYLOAD_KG) > 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "PAYLOAD_LIMIT_EXCEEDED",
                    "Two-wheeler parcel payload capacity must be between 1.00 kg and 50.00 kg."
            );
        }
    }

    private ValidatedVehicleInput validateInput(SaveVehicleRequest request) {
        validateTwoWheelerRequest(request);
        TwoWheelerCategory twoWheelerType = TwoWheelerCategory.requireAllowed(request.twoWheelerType());

        String normalizedReg = normalizeRegistrationNumber(request.registrationNumber());
        if (normalizedReg == null || !normalizedReg.matches(REG_NUMBER_REGEX)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REGISTRATION_NUMBER",
                    "Enter a valid Indian vehicle registration number (e.g. KA03MN4821)."
            );
        }

        String make = trimToNull(request.make());
        String model = trimToNull(request.model());
        String policyNumber = trimToNull(request.insurancePolicyNumber());
        if (make == null || model == null || policyNumber == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_VEHICLE_DETAILS",
                    "Vehicle make, model, and insurance policy number are required."
            );
        }

        if (!isPositive(request.lengthFt()) || !isPositive(request.widthFt()) || !isPositive(request.heightFt())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DIMENSIONS",
                    "Cargo box dimensions (lengthFt, widthFt, heightFt) must be positive."
            );
        }

        if (request.insuranceExpiryDate() == null || !request.insuranceExpiryDate().isAfter(LocalDate.now())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_INSURANCE_EXPIRY",
                    "Insurance expiry date must be in the future."
            );
        }

        return new ValidatedVehicleInput(
                twoWheelerType,
                normalizedReg,
                make,
                model,
                request.payloadCapacityKg(),
                request.lengthFt(),
                request.widthFt(),
                request.heightFt(),
                policyNumber,
                request.insuranceExpiryDate(),
                request.isActive() == null || request.isActive()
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

    private UUID resolveCategoryId(String categoryCode) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.vehicle_categories WHERE code = ? AND is_active = TRUE",
                (rs, i) -> rs.getObject("id", UUID.class),
                categoryCode
        );
        if (ids.isEmpty()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    TwoWheelerCategory.ERROR_CODE,
                    "Active two-wheeler vehicle category not found: " + categoryCode
            );
        }
        return ids.getFirst();
    }

    private TwoWheelerVehicleResponse loadVehicleById(UUID vehicleId) {
        List<TwoWheelerVehicleResponse> rows = jdbc.query(
                vehicleSelectSql("WHERE v.id = ?"),
                this::mapVehicle,
                vehicleId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Vehicle not found: " + vehicleId);
        }
        return rows.getFirst();
    }

    private String vehicleSelectSql(String whereClause) {
        return "SELECT v.id, " +
                "v.driver_id, " +
                "vc.code AS two_wheeler_type, " +
                "v.registration_number, " +
                "v.make, " +
                "v.model, " +
                "v.payload_capacity_kg, " +
                "v.length_ft, " +
                "v.width_ft, " +
                "v.height_ft, " +
                "(SELECT vd.storage_path FROM public.vehicle_documents vd " +
                " WHERE vd.vehicle_id = v.id AND vd.document_type = 'RC' " +
                " ORDER BY vd.updated_at DESC, vd.created_at DESC LIMIT 1) AS rc_doc_path, " +
                "(SELECT vd.storage_path FROM public.vehicle_documents vd " +
                " WHERE vd.vehicle_id = v.id AND vd.document_type = 'INSURANCE' " +
                " ORDER BY vd.updated_at DESC, vd.created_at DESC LIMIT 1) AS insurance_doc_path, " +
                "v.insurance_policy_number, " +
                "v.insurance_expiry_date, " +
                "v.compliance_status::TEXT AS verification_status, " +
                "v.compliance_rejection_reason, " +
                "v.is_active " +
                "FROM public.vehicles v " +
                "JOIN public.vehicle_categories vc ON vc.id = v.category_id " +
                whereClause;
    }

    private TwoWheelerVehicleResponse mapVehicle(ResultSet rs, int rowNum) throws SQLException {
        Date insuranceExpiry = rs.getDate("insurance_expiry_date");
        Boolean isActive = (Boolean) rs.getObject("is_active");
        return new TwoWheelerVehicleResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("driver_id", UUID.class),
                TWO_WHEELER_CATEGORY,
                rs.getString("two_wheeler_type"),
                rs.getString("registration_number"),
                rs.getString("make"),
                rs.getString("model"),
                rs.getBigDecimal("payload_capacity_kg"),
                rs.getBigDecimal("length_ft"),
                rs.getBigDecimal("width_ft"),
                rs.getBigDecimal("height_ft"),
                rs.getString("rc_doc_path"),
                rs.getString("insurance_doc_path"),
                rs.getString("insurance_policy_number"),
                insuranceExpiry != null ? insuranceExpiry.toLocalDate() : null,
                rs.getString("verification_status"),
                rs.getString("compliance_rejection_reason"),
                Boolean.TRUE.equals(isActive)
        );
    }

    private static boolean isPositive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private static String normalizeRegistrationNumber(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT).trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record ExistingVehicleRow(
            UUID id,
            UUID driverId,
            String registrationNumber,
            String complianceStatus
    ) {
    }

    private record ValidatedVehicleInput(
            TwoWheelerCategory twoWheelerType,
            String registrationNumber,
            String make,
            String model,
            BigDecimal payloadCapacityKg,
            BigDecimal lengthFt,
            BigDecimal widthFt,
            BigDecimal heightFt,
            String insurancePolicyNumber,
            LocalDate insuranceExpiryDate,
            boolean isActive
    ) {
    }
}
