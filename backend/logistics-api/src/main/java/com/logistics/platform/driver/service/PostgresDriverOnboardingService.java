package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.ConfirmDocumentUploadRequest;
import com.logistics.platform.driver.dto.DocumentUploadUrlRequest;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverDocumentSpec;
import com.logistics.platform.driver.dto.DriverDocumentStatusDto;
import com.logistics.platform.driver.dto.DriverOnboardingResponse;
import com.logistics.platform.driver.dto.SubmitOnboardingRequest;
import com.logistics.platform.driver.service.StorageSignedUrlService.SignedUploadUrl;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * PostgreSQL-backed driver onboarding and KYC workflow service.
 * Enforces user-scoped private storage paths and guarantees that driver endpoints
 * never mark KYC or uploaded documents as {@code APPROVED}.
 */
public class PostgresDriverOnboardingService implements DriverOnboardingService {

    private static final String STATUS_NOT_SUBMITTED = "NOT_SUBMITTED";
    private static final String STATUS_PENDING = "PENDING";

    private final JdbcTemplate jdbc;
    private final StorageSignedUrlService storageSignedUrlService;

    public PostgresDriverOnboardingService(
            DataSource dataSource,
            StorageSignedUrlService storageSignedUrlService
    ) {
        this(new JdbcTemplate(dataSource), storageSignedUrlService);
    }

    public PostgresDriverOnboardingService(
            JdbcTemplate jdbc,
            StorageSignedUrlService storageSignedUrlService
    ) {
        this.jdbc = jdbc;
        this.storageSignedUrlService = storageSignedUrlService;
    }

    @Override
    @Transactional(readOnly = true)
    public DriverOnboardingResponse getOnboardingStatus(UUID authenticatedUserId) {
        return loadOnboardingSnapshot(authenticatedUserId);
    }

    @Override
    @Transactional
    public DocumentUploadUrlResponse createDocumentUploadUrl(
            UUID authenticatedUserId,
            DocumentUploadUrlRequest request
    ) {
        DriverDocumentSpec spec = DriverDocumentSpec.requireByKey(request.documentType());
        String mimeType = request.mimeType() != null ? request.mimeType().trim().toLowerCase(Locale.ROOT) : "";
        String ext = DriverDocumentSpec.extensionForMimeType(mimeType);
        Long sizeBytesObj = request.sizeBytes();
        if (sizeBytesObj == null || sizeBytesObj < 1L || sizeBytesObj > DriverDocumentSpec.MAX_SIZE_BYTES) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_FILE_SIZE",
                    "File size must be between 1 byte and 5242880 bytes (5 MB)."
            );
        }
        long sizeBytes = sizeBytesObj;

        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        UUID vehicleId = spec.isDriverDocument() ? null : resolveDriverVehicleId(driverId);

        String storagePath = authenticatedUserId + "/" + spec.key() + "-" + UUID.randomUUID() + "." + ext;
        SignedUploadUrl signed = storageSignedUrlService.createSignedUploadUrl(spec.bucket(), storagePath, mimeType);
        String resolvedPath = signed.path();

        UUID documentId = spec.isDriverDocument()
                ? upsertDriverDocumentPending(driverId, spec, resolvedPath, mimeType, sizeBytes)
                : upsertVehicleDocumentPending(vehicleId, spec, resolvedPath, mimeType, sizeBytes);

        Instant now = Instant.now();
        String derivedFileName = extractFileName(resolvedPath);
        return new DocumentUploadUrlResponse(
                documentId,
                spec.key(),
                spec.key(),
                spec.bucket(),
                resolvedPath,
                signed.uploadUrl(),
                signed.token(),
                signed.expiresInSeconds(),
                derivedFileName,
                mimeType,
                sizeBytes,
                STATUS_PENDING,
                now,
                null
        );
    }

    @Override
    @Transactional
    public DriverDocumentStatusDto confirmDocumentUpload(
            UUID authenticatedUserId,
            ConfirmDocumentUploadRequest request
    ) {
        DriverDocumentSpec spec = DriverDocumentSpec.requireByKey(request.documentType());
        String cleanPath = request.storagePath() != null ? request.storagePath().trim() : "";
        String expectedPrefix = authenticatedUserId + "/";
        if (cleanPath.isBlank() || cleanPath.contains("..") || !cleanPath.startsWith(expectedPrefix)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "STORAGE_PATH_FORBIDDEN",
                    "Storage path must belong to the authenticated driver."
            );
        }

        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        DocumentRecord record;
        if (spec.isDriverDocument()) {
            List<DocumentRecord> rows = jdbc.query(
                    "SELECT id, storage_path, mime_type, file_size_bytes, updated_at " +
                            "FROM public.driver_documents " +
                            "WHERE driver_id = ? AND document_type = ?::public.driver_document_type AND storage_path = ? " +
                            "FOR UPDATE",
                    this::mapDocumentRecord,
                    driverId,
                    spec.dbDocumentType(),
                    cleanPath
            );
            if (rows.isEmpty()) {
                throw new ResourceNotFoundException("Uploaded driver document metadata not found.");
            }
            record = rows.getFirst();
            jdbc.update(
                    "UPDATE public.driver_documents " +
                            "SET verification_status = 'PENDING'::public.kyc_status, " +
                            "rejection_reason = NULL, reviewed_by = NULL, reviewed_at = NULL, updated_at = NOW() " +
                            "WHERE id = ?",
                    record.id()
            );
            com.logistics.platform.events.OperationalEventService.emit(
                    jdbc,
                    com.logistics.platform.events.OperationalEventRequest.info(
                            "kyc:doc_submitted:" + record.id() + ":" + System.currentTimeMillis(),
                            "DRIVER_DOCUMENT_SUBMITTED",
                            com.logistics.platform.events.AdminEventCategory.KYC,
                            authenticatedUserId,
                            "DRIVER",
                            null,
                            "KYC",
                            driverId,
                            "KYC Document Submitted — " + spec.label(),
                            "Driver submitted/resubmitted " + spec.label() + " for verification.",
                            "/super-admin/kyc",
                            java.util.Map.of("driverId", driverId.toString(), "documentType", spec.dbDocumentType())
                    )
            );
        } else {
            UUID vehicleId = resolveDriverVehicleId(driverId);
            List<DocumentRecord> rows = jdbc.query(
                    "SELECT id, storage_path, mime_type, file_size_bytes, updated_at " +
                            "FROM public.vehicle_documents " +
                            "WHERE vehicle_id = ? AND document_type = ? AND storage_path = ? " +
                            "FOR UPDATE",
                    this::mapDocumentRecord,
                    vehicleId,
                    spec.dbDocumentType(),
                    cleanPath
            );
            if (rows.isEmpty()) {
                throw new ResourceNotFoundException("Uploaded vehicle document metadata not found.");
            }
            record = rows.getFirst();
            jdbc.update(
                    "UPDATE public.vehicle_documents " +
                            "SET verification_status = 'PENDING'::public.kyc_status, " +
                            "rejection_reason = NULL, reviewed_by = NULL, reviewed_at = NULL, updated_at = NOW() " +
                            "WHERE id = ?",
                    record.id()
            );
            com.logistics.platform.events.OperationalEventService.emit(
                    jdbc,
                    com.logistics.platform.events.OperationalEventRequest.info(
                            "vehicle:doc_submitted:" + record.id() + ":" + System.currentTimeMillis(),
                            "VEHICLE_DOCUMENT_SUBMITTED",
                            com.logistics.platform.events.AdminEventCategory.VEHICLES,
                            authenticatedUserId,
                            "DRIVER",
                            null,
                            "VEHICLE",
                            vehicleId,
                            "Vehicle Document Submitted — " + spec.label(),
                            "Driver submitted/resubmitted vehicle document (" + spec.label() + ") for review.",
                            "/super-admin/vehicles",
                            java.util.Map.of("vehicleId", vehicleId.toString(), "documentType", spec.dbDocumentType())
                    )
            );
        }

        return new DriverDocumentStatusDto(
                spec.key(),
                spec.label(),
                spec.required(),
                STATUS_PENDING,
                extractFileName(record.storagePath()),
                record.mimeType(),
                record.sizeBytes(),
                record.storagePath(),
                Instant.now(),
                null
        );
    }

    @Override
    @Transactional
    public DriverOnboardingResponse submitOnboarding(UUID authenticatedUserId, SubmitOnboardingRequest request) {
        if (!request.declarationAccepted()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "DECLARATION_REQUIRED",
                    "Compliance declaration must be accepted before submitting."
            );
        }
        if (request.licenseExpiryDate() == null || !request.licenseExpiryDate().isAfter(LocalDate.now())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_LICENSE_EXPIRY",
                    "Driving licence expiry date must be in the future."
            );
        }

        String licenseClass = trimToNull(request.licenseClass());
        if (!"MCWG".equals(licenseClass) && !"MCWOG".equals(licenseClass)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_LICENSE_CLASS",
                    "Licence class must be MCWG or MCWOG."
            );
        }

        String licenseNumber = normalizeAlphaNumeric(request.licenseNumber());
        if (licenseNumber == null || !licenseNumber.matches("^[A-Z]{2}\\d{2}[A-Z0-9]{9,13}$")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_LICENSE_NUMBER",
                    "Enter a valid Indian Driving Licence number."
            );
        }

        String govIdType = trimToNull(request.governmentIdType());
        String maskedGovId = maskGovernmentId(govIdType, request.governmentIdMasked());
        String holderName = trimToNull(request.bankAccountHolder());
        String bankName = trimToNull(request.bankName());
        String maskedAccount = maskAccountNumber(request.bankAccountMasked());
        String ifscCode = trimToNull(request.bankIfscCode());
        String upiId = trimToNull(request.bankUpiId());

        if (ifscCode == null || !ifscCode.matches("^[A-Z]{4}0[A-Z0-9]{6}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IFSC", "Enter a valid 11-character uppercase IFSC code.");
        }
        if (upiId != null && !upiId.matches("^[a-zA-Z0-9._-]{2,}@[a-zA-Z]{2,}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_UPI_ID", "Enter a valid UPI ID.");
        }

        UUID driverId = resolveDriverProfileId(authenticatedUserId);

        // KYC approval is strictly server/admin-controlled; submission ALWAYS sets PENDING.
        try {
            jdbc.update(
                    "UPDATE public.driver_profiles " +
                            "SET government_id_type = ?, government_id_masked = ?, " +
                            "license_number = ?, license_expiry_date = ?, license_class = ?, " +
                            "kyc_status = 'PENDING'::public.kyc_status, " +
                            "availability_status = 'OFFLINE'::public.driver_availability, " +
                            "kyc_rejection_reason = NULL, " +
                            "onboarding_submitted_at = NOW() " +
                            "WHERE id = ?",
                    govIdType,
                    maskedGovId,
                    licenseNumber,
                    Date.valueOf(request.licenseExpiryDate()),
                    licenseClass,
                    driverId
            );
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "LICENSE_NUMBER_ALREADY_REGISTERED",
                    "This driving licence number is already registered to another driver."
            );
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
        long submitTs = System.currentTimeMillis();
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "kyc:onboarding:" + driverId + ":" + submitTs,
                        "DRIVER_KYC_SUBMITTED",
                        com.logistics.platform.events.AdminEventCategory.KYC,
                        authenticatedUserId,
                        "DRIVER",
                        null,
                        "KYC",
                        driverId,
                        "Driver Onboarding & KYC Submitted",
                        "Driver " + driverId + " submitted full KYC onboarding details for review.",
                        "/super-admin/kyc",
                        java.util.Map.of("driverId", driverId.toString(), "licenseClass", licenseClass)
                )
        );
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "bank:submitted:" + driverId + ":" + submitTs,
                        "BANK_ACCOUNT_SUBMITTED",
                        com.logistics.platform.events.AdminEventCategory.PAYOUTS,
                        authenticatedUserId,
                        "DRIVER",
                        null,
                        "BANK_ACCOUNT",
                        driverId,
                        "Bank Account Submitted for Review",
                        "Driver " + driverId + " submitted bank account (" + maskedAccount + ", " + ifscCode + ") for verification.",
                        "/super-admin/payouts",
                        java.util.Map.of("driverId", driverId.toString(), "bankName", bankName)
                )
        );

        return loadOnboardingSnapshot(authenticatedUserId);
    }

    private UUID upsertDriverDocumentPending(
            UUID driverId,
            DriverDocumentSpec spec,
            String storagePath,
            String mimeType,
            long sizeBytes
    ) {
        List<UUID> existingIds = jdbc.query(
                "SELECT id FROM public.driver_documents " +
                        "WHERE driver_id = ? AND document_type = ?::public.driver_document_type " +
                        "ORDER BY updated_at DESC, created_at DESC LIMIT 1 FOR UPDATE",
                (rs, i) -> rs.getObject("id", UUID.class),
                driverId,
                spec.dbDocumentType()
        );

        if (!existingIds.isEmpty()) {
            UUID existingId = existingIds.getFirst();
            jdbc.update(
                    "UPDATE public.driver_documents " +
                            "SET storage_bucket = ?, storage_path = ?, mime_type = ?, file_size_bytes = ?, " +
                            "verification_status = 'PENDING'::public.kyc_status, " +
                            "rejection_reason = NULL, reviewed_by = NULL, reviewed_at = NULL " +
                            "WHERE id = ?",
                    spec.bucket(),
                    storagePath,
                    mimeType,
                    sizeBytes,
                    existingId
            );
            return existingId;
        }

        return jdbc.queryForObject(
                "INSERT INTO public.driver_documents (" +
                        "driver_id, document_type, storage_bucket, storage_path, mime_type, file_size_bytes, verification_status" +
                        ") VALUES (?, ?::public.driver_document_type, ?, ?, ?, ?, 'PENDING'::public.kyc_status) " +
                        "RETURNING id",
                UUID.class,
                driverId,
                spec.dbDocumentType(),
                spec.bucket(),
                storagePath,
                mimeType,
                sizeBytes
        );
    }

    private UUID upsertVehicleDocumentPending(
            UUID vehicleId,
            DriverDocumentSpec spec,
            String storagePath,
            String mimeType,
            long sizeBytes
    ) {
        List<UUID> existingIds = jdbc.query(
                "SELECT id FROM public.vehicle_documents " +
                        "WHERE vehicle_id = ? AND document_type = ? " +
                        "ORDER BY updated_at DESC, created_at DESC LIMIT 1 FOR UPDATE",
                (rs, i) -> rs.getObject("id", UUID.class),
                vehicleId,
                spec.dbDocumentType()
        );

        if (!existingIds.isEmpty()) {
            UUID existingId = existingIds.getFirst();
            jdbc.update(
                    "UPDATE public.vehicle_documents " +
                            "SET storage_bucket = ?, storage_path = ?, mime_type = ?, file_size_bytes = ?, " +
                            "verification_status = 'PENDING'::public.kyc_status, " +
                            "rejection_reason = NULL, reviewed_by = NULL, reviewed_at = NULL " +
                            "WHERE id = ?",
                    spec.bucket(),
                    storagePath,
                    mimeType,
                    sizeBytes,
                    existingId
            );
            return existingId;
        }

        return jdbc.queryForObject(
                "INSERT INTO public.vehicle_documents (" +
                        "vehicle_id, document_type, storage_bucket, storage_path, mime_type, file_size_bytes, verification_status" +
                        ") VALUES (?, ?, ?, ?, ?, ?, 'PENDING'::public.kyc_status) " +
                        "RETURNING id",
                UUID.class,
                vehicleId,
                spec.dbDocumentType(),
                spec.bucket(),
                storagePath,
                mimeType,
                sizeBytes
        );
    }

    private DriverOnboardingResponse loadOnboardingSnapshot(UUID authenticatedUserId) {
        List<OnboardingHeaderRow> headers = jdbc.query(
                "SELECT dp.id AS driver_id, " +
                        "dp.kyc_status::TEXT AS kyc_status, " +
                        "dp.kyc_rejection_reason, " +
                        "dp.onboarding_submitted_at, " +
                        "dp.government_id_type, " +
                        "dp.government_id_masked, " +
                        "dp.license_number, " +
                        "dp.license_expiry_date, " +
                        "dp.license_class, " +
                        "dba.account_holder_name AS bank_account_holder, " +
                        "dba.bank_name AS bank_name, " +
                        "dba.account_number_masked AS bank_account_masked, " +
                        "dba.ifsc_code AS bank_ifsc_code, " +
                        "dba.upi_id AS bank_upi_id " +
                        "FROM public.driver_profiles dp " +
                        "LEFT JOIN public.driver_bank_accounts dba ON dba.driver_id = dp.id " +
                        "WHERE dp.user_id = ?",
                (rs, i) -> {
                    Date expiry = rs.getDate("license_expiry_date");
                    return new OnboardingHeaderRow(
                            rs.getObject("driver_id", UUID.class),
                            rs.getString("kyc_status"),
                            rs.getString("kyc_rejection_reason"),
                            toInstant(rs.getTimestamp("onboarding_submitted_at")),
                            rs.getString("government_id_type"),
                            rs.getString("government_id_masked"),
                            rs.getString("license_number"),
                            expiry != null ? expiry.toLocalDate() : null,
                            rs.getString("license_class"),
                            rs.getString("bank_account_holder"),
                            rs.getString("bank_name"),
                            rs.getString("bank_account_masked"),
                            rs.getString("bank_ifsc_code"),
                            rs.getString("bank_upi_id")
                    );
                },
                authenticatedUserId
        );
        if (headers.isEmpty()) {
            throw new ResourceNotFoundException("Driver profile not found for authenticated user.");
        }
        OnboardingHeaderRow header = headers.getFirst();

        Map<String, StoredDocRow> storedByDbType = new LinkedHashMap<>();
        List<StoredDocRow> driverDocs = jdbc.query(
                "SELECT document_type::TEXT AS document_type, verification_status::TEXT AS verification_status, " +
                        "storage_path, mime_type, file_size_bytes, rejection_reason, updated_at " +
                        "FROM public.driver_documents WHERE driver_id = ? ORDER BY updated_at DESC",
                this::mapStoredDocRow,
                header.driverId()
        );
        for (StoredDocRow doc : driverDocs) {
            storedByDbType.putIfAbsent("driver:" + doc.dbDocumentType(), doc);
        }

        List<UUID> vehicleIds = jdbc.query(
                "SELECT id FROM public.vehicles WHERE driver_id = ? ORDER BY is_active DESC, created_at DESC LIMIT 1",
                (rs, i) -> rs.getObject("id", UUID.class),
                header.driverId()
        );
        if (!vehicleIds.isEmpty()) {
            List<StoredDocRow> vehicleDocs = jdbc.query(
                    "SELECT document_type, verification_status::TEXT AS verification_status, " +
                            "storage_path, mime_type, file_size_bytes, rejection_reason, updated_at " +
                            "FROM public.vehicle_documents WHERE vehicle_id = ? ORDER BY updated_at DESC",
                    this::mapStoredDocRow,
                    vehicleIds.getFirst()
            );
            for (StoredDocRow doc : vehicleDocs) {
                storedByDbType.putIfAbsent("vehicle:" + doc.dbDocumentType(), doc);
            }
        }

        Map<String, DriverDocumentStatusDto> documents = new LinkedHashMap<>();
        for (DriverDocumentSpec spec : DriverDocumentSpec.values()) {
            String lookupKey = (spec.isDriverDocument() ? "driver:" : "vehicle:") + spec.dbDocumentType();
            StoredDocRow stored = storedByDbType.get(lookupKey);
            if (stored != null) {
                documents.put(spec.key(), new DriverDocumentStatusDto(
                        spec.key(),
                        spec.label(),
                        spec.required(),
                        stored.status(),
                        extractFileName(stored.storagePath()),
                        stored.mimeType(),
                        stored.sizeBytes(),
                        stored.storagePath(),
                        stored.uploadedAt(),
                        stored.rejectionReason()
                ));
            } else {
                documents.put(spec.key(), new DriverDocumentStatusDto(
                        spec.key(),
                        spec.label(),
                        spec.required(),
                        STATUS_NOT_SUBMITTED,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                ));
            }
        }

        return new DriverOnboardingResponse(
                header.kycStatus(),
                header.rejectionReason(),
                header.submittedAt(),
                header.governmentIdType(),
                header.governmentIdMasked(),
                header.licenseNumber(),
                header.licenseExpiryDate(),
                header.licenseClass(),
                header.bankAccountHolder(),
                header.bankName(),
                header.bankAccountMasked(),
                header.bankIfscCode(),
                header.bankUpiId(),
                documents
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

    private UUID resolveDriverVehicleId(UUID driverId) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.vehicles WHERE driver_id = ? ORDER BY is_active DESC, created_at DESC LIMIT 1",
                (rs, i) -> rs.getObject("id", UUID.class),
                driverId
        );
        if (ids.isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "VEHICLE_NOT_REGISTERED",
                    "Please register your two-wheeler vehicle before uploading vehicle documents."
            );
        }
        return ids.getFirst();
    }

    private DocumentRecord mapDocumentRecord(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new DocumentRecord(
                rs.getObject("id", UUID.class),
                rs.getString("storage_path"),
                rs.getString("mime_type"),
                rs.getLong("file_size_bytes"),
                toInstant(rs.getTimestamp("updated_at"))
        );
    }

    private StoredDocRow mapStoredDocRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new StoredDocRow(
                rs.getString("document_type"),
                rs.getString("verification_status"),
                rs.getString("storage_path"),
                rs.getString("mime_type"),
                rs.getLong("file_size_bytes"),
                rs.getString("rejection_reason"),
                toInstant(rs.getTimestamp("updated_at"))
        );
    }

    private static String extractFileName(String storagePath) {
        if (storagePath == null || storagePath.isBlank()) {
            return null;
        }
        int idx = storagePath.lastIndexOf('/');
        return idx >= 0 ? storagePath.substring(idx + 1) : storagePath;
    }

    private static String maskGovernmentId(String idType, String rawOrMasked) {
        String compact = rawOrMasked == null ? "" : rawOrMasked.trim().replaceAll("\\s+", "");
        if ("AADHAAR".equals(idType)) {
            if (compact.matches("^[Xx*]{4}-?[Xx*]{4}-?\\d{4}$")) {
                return "XXXX-XXXX-" + compact.substring(compact.length() - 4);
            }
            if (compact.matches("^\\d{12}$")) {
                return "XXXX-XXXX-" + compact.substring(8);
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GOVERNMENT_ID", "Enter a valid 12-digit or masked Aadhaar number.");
        }
        if ("PAN".equals(idType)) {
            String upper = compact.toUpperCase(Locale.ROOT);
            if (upper.matches("^([A-Z]{5}\\d{4}[A-Z]|X{5}\\d{4}[A-Z])$")) {
                return "XXXXX" + upper.substring(5);
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GOVERNMENT_ID", "Enter a valid 10-character PAN.");
        }
        if ("VOTER_ID".equals(idType)) {
            String upper = compact.toUpperCase(Locale.ROOT);
            if (upper.matches("^[A-Z]{3}\\d{7}$")) {
                return upper;
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GOVERNMENT_ID", "Enter a valid Voter ID.");
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GOVERNMENT_ID", "Government ID type must be AADHAAR, PAN, or VOTER_ID.");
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
                "Bank account must be a valid 9-18 digit or masked account number."
        );
    }

    private static String normalizeAlphaNumeric(String value) {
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

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private record OnboardingHeaderRow(
            UUID driverId,
            String kycStatus,
            String rejectionReason,
            Instant submittedAt,
            String governmentIdType,
            String governmentIdMasked,
            String licenseNumber,
            LocalDate licenseExpiryDate,
            String licenseClass,
            String bankAccountHolder,
            String bankName,
            String bankAccountMasked,
            String bankIfscCode,
            String bankUpiId
    ) {
    }

    private record DocumentRecord(
            UUID id,
            String storagePath,
            String mimeType,
            long sizeBytes,
            Instant updatedAt
    ) {
    }

    private record StoredDocRow(
            String dbDocumentType,
            String status,
            String storagePath,
            String mimeType,
            long sizeBytes,
            String rejectionReason,
            Instant uploadedAt
    ) {
    }
}
