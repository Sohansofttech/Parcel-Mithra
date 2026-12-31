package com.logistics.platform.admin.service;

import com.logistics.platform.admin.dto.AdminReviewRequest;
import com.logistics.platform.auth.entity.Profile;
import com.logistics.platform.auth.repository.ProfileRepository;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.DriverDocumentResponse;
import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.driver.entity.DriverAvailability;
import com.logistics.platform.driver.entity.DriverDocument;
import com.logistics.platform.driver.entity.DriverProfile;
import com.logistics.platform.driver.entity.DriverVerification;
import com.logistics.platform.driver.entity.DriverDocumentType;
import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.driver.mapper.DriverMapper;
import com.logistics.platform.driver.repository.DriverDocumentRepository;
import com.logistics.platform.driver.repository.DriverProfileRepository;
import com.logistics.platform.driver.repository.DriverVerificationRepository;
import com.logistics.platform.security.SecurityUtils;
import com.logistics.platform.storage.SignedDownloadUrlResponse;
import com.logistics.platform.storage.SupabaseStorageService;
import com.logistics.platform.vehicle.dto.VehicleDocumentResponse;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import com.logistics.platform.vehicle.entity.Vehicle;
import com.logistics.platform.vehicle.entity.VehicleDocument;
import com.logistics.platform.vehicle.mapper.VehicleMapper;
import com.logistics.platform.vehicle.repository.VehicleDocumentRepository;
import com.logistics.platform.vehicle.repository.VehicleRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AdminVerificationService {

    private final ObjectProvider<DriverProfileRepository> driverRepositoryProvider;
    private final ObjectProvider<DriverDocumentRepository> driverDocRepositoryProvider;
    private final ObjectProvider<DriverVerificationRepository> driverVerificationRepositoryProvider;
    private final ObjectProvider<VehicleRepository> vehicleRepositoryProvider;
    private final ObjectProvider<VehicleDocumentRepository> vehicleDocRepositoryProvider;
    private final ObjectProvider<ProfileRepository> profileRepositoryProvider;
    private final ObjectProvider<SupabaseStorageService> storageServiceProvider;
    private final DriverMapper driverMapper;
    private final VehicleMapper vehicleMapper;

    public record DocumentFilePayload(
            byte[] bytes,
            String contentType,
            String fileName
    ) {
    }

    @Autowired
    public AdminVerificationService(
            ObjectProvider<DriverProfileRepository> driverRepositoryProvider,
            ObjectProvider<DriverDocumentRepository> driverDocRepositoryProvider,
            ObjectProvider<DriverVerificationRepository> driverVerificationRepositoryProvider,
            ObjectProvider<VehicleRepository> vehicleRepositoryProvider,
            ObjectProvider<VehicleDocumentRepository> vehicleDocRepositoryProvider,
            ObjectProvider<ProfileRepository> profileRepositoryProvider,
            ObjectProvider<SupabaseStorageService> storageServiceProvider,
            DriverMapper driverMapper,
            VehicleMapper vehicleMapper
    ) {
        this.driverRepositoryProvider = driverRepositoryProvider;
        this.driverDocRepositoryProvider = driverDocRepositoryProvider;
        this.driverVerificationRepositoryProvider = driverVerificationRepositoryProvider;
        this.vehicleRepositoryProvider = vehicleRepositoryProvider;
        this.vehicleDocRepositoryProvider = vehicleDocRepositoryProvider;
        this.profileRepositoryProvider = profileRepositoryProvider;
        this.storageServiceProvider = storageServiceProvider;
        this.driverMapper = driverMapper;
        this.vehicleMapper = vehicleMapper;
    }

    /** Backward-compatible 8-argument constructor used by existing unit tests. */
    public AdminVerificationService(
            ObjectProvider<DriverProfileRepository> driverRepositoryProvider,
            ObjectProvider<DriverDocumentRepository> driverDocRepositoryProvider,
            ObjectProvider<DriverVerificationRepository> driverVerificationRepositoryProvider,
            ObjectProvider<VehicleRepository> vehicleRepositoryProvider,
            ObjectProvider<VehicleDocumentRepository> vehicleDocRepositoryProvider,
            ObjectProvider<ProfileRepository> profileRepositoryProvider,
            DriverMapper driverMapper,
            VehicleMapper vehicleMapper
    ) {
        this(
                driverRepositoryProvider,
                driverDocRepositoryProvider,
                driverVerificationRepositoryProvider,
                vehicleRepositoryProvider,
                vehicleDocRepositoryProvider,
                profileRepositoryProvider,
                null,
                driverMapper,
                vehicleMapper
        );
    }

    @Transactional(readOnly = true)
    public List<DriverProfileResponse> listPendingDrivers(Authentication authentication) {
        requireAdminReviewerId(authentication);
        return requireDriverRepository().findByKycStatusOrderByUpdatedAtAsc(KycStatus.PENDING)
                .stream()
                .map(driver -> driverMapper.toProfileResponse(driver, findProfile(driver.getUserId())))
                .toList();
    }

    @Transactional
    public DriverProfileResponse reviewDriverKyc(
            Authentication authentication,
            UUID driverId,
            AdminReviewRequest request
    ) {
        UUID reviewerId = requireAdminReviewerId(authentication);
        String validatedReason = validateDecisionAndReason(request);

        DriverProfile driver = requireDriver(driverId);
        KycStatus previousStatus = driver.getKycStatus();
        KycStatus newStatus = request.status();

        if (newStatus == KycStatus.APPROVED) {
            Map<DriverDocumentType, KycStatus> latestStatus = new EnumMap<>(DriverDocumentType.class);
            for (DriverDocument document : requireDriverDocRepository().findByDriverIdOrderByUpdatedAtDesc(driverId)) {
                latestStatus.putIfAbsent(document.getDocumentType(), document.getVerificationStatus());
            }
            for (DriverDocumentType required : EnumSet.of(
                    DriverDocumentType.AADHAAR_MASKED,
                    DriverDocumentType.DRIVING_LICENSE_FRONT,
                    DriverDocumentType.SELFIE_LIVE,
                    DriverDocumentType.BANK_PROOF
            )) {
                if (latestStatus.get(required) != KycStatus.APPROVED) {
                    throw new ApiException(HttpStatus.CONFLICT, "DRIVER_KYC_DOCUMENTS_INCOMPLETE",
                            "Every mandatory driver document must be approved before final KYC approval.");
                }
            }
        }

        if (previousStatus == newStatus) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "ALREADY_IN_TARGET_STATUS",
                    "Driver KYC is already " + newStatus + "."
            );
        }

        driver.setKycStatus(newStatus);
        driver.setKycRejectionReason(newStatus == KycStatus.REJECTED ? validatedReason : null);
        if (newStatus == KycStatus.REJECTED) {
            driver.setAvailabilityStatus(DriverAvailability.OFFLINE);
        }
        DriverProfile saved = requireDriverRepository().save(driver);

        DriverVerification audit = new DriverVerification();
        audit.setDriverId(driver.getId());
        audit.setDocumentId(null);
        audit.setPreviousStatus(previousStatus);
        audit.setNewStatus(newStatus);
        audit.setReason(validatedReason);
        audit.setReviewedBy(reviewerId);
        audit.setReviewedAt(Instant.now());
        requireDriverVerificationRepository().save(audit);
        com.logistics.platform.events.OperationalEventService.emit(
                new com.logistics.platform.events.OperationalEventRequest(
                        "kyc:reviewed:" + driverId + ":" + newStatus.name() + ":" + System.currentTimeMillis(),
                        "DRIVER_KYC_" + newStatus.name(),
                        com.logistics.platform.events.AdminEventCategory.KYC,
                        newStatus == KycStatus.REJECTED ? "WARNING" : "INFO",
                        reviewerId,
                        "SUPER_ADMIN",
                        null,
                        "KYC",
                        driverId,
                        "Driver KYC " + newStatus.name(),
                        "Driver " + driverId + " KYC marked " + newStatus.name() + (validatedReason != null ? ". Reason: " + validatedReason : "."),
                        "/super-admin/kyc",
                        java.util.Map.of("driverId", driverId.toString(), "status", newStatus.name())
                )
        );

        return driverMapper.toProfileResponse(saved, findProfile(saved.getUserId()));
    }

    @Transactional(readOnly = true)
    public List<DriverDocumentResponse> listDriverDocuments(Authentication authentication, UUID driverId) {
        requireAdminReviewerId(authentication);
        requireDriver(driverId);
        return requireDriverDocRepository().findByDriverIdOrderByUpdatedAtDesc(driverId)
                .stream()
                .map(doc -> driverMapper.toDocumentResponse(doc, null))
                .toList();
    }

    @Transactional
    public DriverDocumentResponse reviewDriverDocument(
            Authentication authentication,
            UUID driverId,
            UUID documentId,
            AdminReviewRequest request
    ) {
        UUID reviewerId = requireAdminReviewerId(authentication);
        String validatedReason = validateDecisionAndReason(request);
        requireDriver(driverId);

        DriverDocument doc = requireDriverDocRepository().findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver document not found."));

        if (!doc.getDriverId().equals(driverId)) {
            throw new ForbiddenException("Document does not belong to the specified driver.");
        }

        KycStatus previousStatus = doc.getVerificationStatus();
        KycStatus newStatus = request.status();
        if (previousStatus == newStatus) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "ALREADY_IN_TARGET_STATUS",
                    "Driver document is already " + newStatus + "."
            );
        }

        Instant reviewedAt = Instant.now();
        doc.setVerificationStatus(newStatus);
        doc.setReviewedBy(reviewerId);
        doc.setReviewedAt(reviewedAt);
        doc.setRejectionReason(newStatus == KycStatus.REJECTED ? validatedReason : null);
        DriverDocument saved = requireDriverDocRepository().save(doc);

        DriverVerification audit = new DriverVerification();
        audit.setDriverId(driverId);
        audit.setDocumentId(saved.getId());
        audit.setPreviousStatus(previousStatus);
        audit.setNewStatus(newStatus);
        audit.setReason(validatedReason);
        audit.setReviewedBy(reviewerId);
        audit.setReviewedAt(reviewedAt);
        requireDriverVerificationRepository().save(audit);

        return driverMapper.toDocumentResponse(saved, null);
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> listPendingVehicles(Authentication authentication) {
        requireAdminReviewerId(authentication);
        return requireVehicleRepository().findByComplianceStatusOrderByCreatedAtAsc(KycStatus.PENDING)
                .stream()
                .map(vehicleMapper::toVehicleResponse)
                .toList();
    }

    @Transactional
    public VehicleResponse reviewVehicleCompliance(
            Authentication authentication,
            UUID vehicleId,
            AdminReviewRequest request
    ) {
        UUID reviewerId = requireAdminReviewerId(authentication);
        validateDecisionAndReason(request);

        Vehicle vehicle = requireVehicle(vehicleId);
        KycStatus previousStatus = vehicle.getComplianceStatus();
        KycStatus newStatus = request.status();

        if (newStatus == KycStatus.APPROVED) {
            Map<com.logistics.platform.vehicle.entity.VehicleDocumentType, KycStatus> latestStatus = new EnumMap<>(com.logistics.platform.vehicle.entity.VehicleDocumentType.class);
            for (VehicleDocument document : requireVehicleDocRepository().findByVehicleIdOrderByUpdatedAtDesc(vehicleId)) {
                latestStatus.putIfAbsent(document.getDocumentType(), document.getVerificationStatus());
            }
            for (com.logistics.platform.vehicle.entity.VehicleDocumentType required : EnumSet.of(
                    com.logistics.platform.vehicle.entity.VehicleDocumentType.RC,
                    com.logistics.platform.vehicle.entity.VehicleDocumentType.INSURANCE
            )) {
                if (latestStatus.get(required) != KycStatus.APPROVED) {
                    throw new ApiException(HttpStatus.CONFLICT, "VEHICLE_DOCUMENTS_INCOMPLETE",
                            "Vehicle RC and insurance documents must be approved before vehicle approval.");
                }
            }
        }
        if (previousStatus == newStatus) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "ALREADY_IN_TARGET_STATUS",
                    "Vehicle compliance is already " + newStatus + "."
            );
        }

        vehicle.setComplianceStatus(newStatus);
        vehicle.setComplianceReviewedAt(Instant.now());
        vehicle.setComplianceReviewedBy(reviewerId);
        vehicle.setComplianceRejectionReason(newStatus == KycStatus.REJECTED ? request.reason().trim() : null);
        if (newStatus == KycStatus.REJECTED) {
            vehicle.setAvailable(false);
        }
        Vehicle savedVehicle = requireVehicleRepository().save(vehicle);
        com.logistics.platform.events.OperationalEventService.emit(
                new com.logistics.platform.events.OperationalEventRequest(
                        "vehicle:reviewed:" + vehicleId + ":" + newStatus.name() + ":" + System.currentTimeMillis(),
                        "VEHICLE_COMPLIANCE_" + newStatus.name(),
                        com.logistics.platform.events.AdminEventCategory.VEHICLES,
                        newStatus == KycStatus.REJECTED ? "WARNING" : "INFO",
                        reviewerId,
                        "SUPER_ADMIN",
                        null,
                        "VEHICLE",
                        vehicleId,
                        "Vehicle " + newStatus.name() + " — " + savedVehicle.getRegistrationNumber(),
                        "Vehicle compliance marked " + newStatus.name() + (request.reason() != null && !request.reason().isBlank() ? ". Reason: " + request.reason().trim() : "."),
                        "/super-admin/vehicles",
                        java.util.Map.of("vehicleId", vehicleId.toString(), "status", newStatus.name())
                )
        );
        return vehicleMapper.toVehicleResponse(savedVehicle);
    }

    @Transactional(readOnly = true)
    public List<VehicleDocumentResponse> listVehicleDocuments(Authentication authentication, UUID vehicleId) {
        requireAdminReviewerId(authentication);
        requireVehicle(vehicleId);
        return requireVehicleDocRepository().findByVehicleIdOrderByUpdatedAtDesc(vehicleId)
                .stream()
                .map(doc -> vehicleMapper.toDocumentResponse(doc, null))
                .toList();
    }

    @Transactional
    public VehicleDocumentResponse reviewVehicleDocument(
            Authentication authentication,
            UUID vehicleId,
            UUID documentId,
            AdminReviewRequest request
    ) {
        UUID reviewerId = requireAdminReviewerId(authentication);
        String validatedReason = validateDecisionAndReason(request);
        requireVehicle(vehicleId);

        VehicleDocument doc = requireVehicleDocRepository().findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle document not found."));

        if (!doc.getVehicleId().equals(vehicleId)) {
            throw new ForbiddenException("Document does not belong to the specified vehicle.");
        }

        KycStatus previousStatus = doc.getVerificationStatus();
        KycStatus newStatus = request.status();
        if (previousStatus == newStatus) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "ALREADY_IN_TARGET_STATUS",
                    "Vehicle document is already " + newStatus + "."
            );
        }

        doc.setVerificationStatus(newStatus);
        doc.setReviewedBy(reviewerId);
        doc.setReviewedAt(Instant.now());
        doc.setRejectionReason(newStatus == KycStatus.REJECTED ? validatedReason : null);

        return vehicleMapper.toDocumentResponse(requireVehicleDocRepository().save(doc), null);
    }

    @Transactional(readOnly = true)
    public SignedDownloadUrlResponse createDriverDocumentPreview(
            Authentication authentication,
            UUID driverId,
            UUID documentId
    ) {
        requireAdminReviewerId(authentication);
        DriverProfile driver = requireDriver(driverId);
        DriverDocument doc = requireDriverDocRepository().findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver document not found."));
        if (!doc.getDriverId().equals(driverId)) {
            throw new ResourceNotFoundException("Driver document not found for the specified driver.");
        }
        SupabaseStorageService storage = requireConfiguredStorage();
        String signedUrl = storage.createSignedDownloadUrl(doc.getStorageBucket(), doc.getStoragePath());
        int ttl = Math.max(30, storage.getSignedUrlTtlSeconds());
        Profile profile = findProfile(driver.getUserId());
        String ownerName = profile != null ? profile.getFullName() : null;
        return new SignedDownloadUrlResponse(
                doc.getId(),
                doc.getStorageBucket(),
                doc.getStoragePath(),
                signedUrl,
                ttl,
                extractSafeFileName(doc.getStoragePath(), doc.getDocumentType().name(), doc.getMimeType()),
                normalizePreviewMimeType(doc.getMimeType(), doc.getStoragePath()),
                doc.getFileSizeBytes(),
                doc.getDocumentType().name(),
                ownerName,
                doc.getVerificationStatus().name(),
                doc.getCreatedAt(),
                Instant.now().plusSeconds(ttl)
        );
    }

    @Transactional(readOnly = true)
    public DocumentFilePayload downloadDriverDocumentFile(
            Authentication authentication,
            UUID driverId,
            UUID documentId
    ) {
        requireAdminReviewerId(authentication);
        requireDriver(driverId);
        DriverDocument doc = requireDriverDocRepository().findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver document not found."));
        if (!doc.getDriverId().equals(driverId)) {
            throw new ResourceNotFoundException("Driver document not found for the specified driver.");
        }
        SupabaseStorageService storage = requireConfiguredStorage();
        SupabaseStorageService.StoredObjectData data = storage.downloadObject(doc.getStorageBucket(), doc.getStoragePath());
        String mime = normalizePreviewMimeType(doc.getMimeType() != null ? doc.getMimeType() : data.contentType(), doc.getStoragePath());
        String fileName = extractSafeFileName(doc.getStoragePath(), doc.getDocumentType().name(), mime);
        return new DocumentFilePayload(data.bytes(), mime, fileName);
    }

    @Transactional(readOnly = true)
    public SignedDownloadUrlResponse createVehicleDocumentPreview(
            Authentication authentication,
            UUID vehicleId,
            UUID documentId
    ) {
        requireAdminReviewerId(authentication);
        Vehicle vehicle = requireVehicle(vehicleId);
        VehicleDocument doc = requireVehicleDocRepository().findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle document not found."));
        if (!doc.getVehicleId().equals(vehicleId)) {
            throw new ResourceNotFoundException("Vehicle document not found for the specified vehicle.");
        }
        SupabaseStorageService storage = requireConfiguredStorage();
        String signedUrl = storage.createSignedDownloadUrl(doc.getStorageBucket(), doc.getStoragePath());
        int ttl = Math.max(30, storage.getSignedUrlTtlSeconds());
        String ownerName = resolveDriverName(vehicle.getDriverId());
        return new SignedDownloadUrlResponse(
                doc.getId(),
                doc.getStorageBucket(),
                doc.getStoragePath(),
                signedUrl,
                ttl,
                extractSafeFileName(doc.getStoragePath(), doc.getDocumentType().name(), doc.getMimeType()),
                normalizePreviewMimeType(doc.getMimeType(), doc.getStoragePath()),
                doc.getFileSizeBytes(),
                doc.getDocumentType().name(),
                ownerName,
                doc.getVerificationStatus().name(),
                doc.getCreatedAt(),
                Instant.now().plusSeconds(ttl)
        );
    }

    @Transactional(readOnly = true)
    public DocumentFilePayload downloadVehicleDocumentFile(
            Authentication authentication,
            UUID vehicleId,
            UUID documentId
    ) {
        requireAdminReviewerId(authentication);
        requireVehicle(vehicleId);
        VehicleDocument doc = requireVehicleDocRepository().findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle document not found."));
        if (!doc.getVehicleId().equals(vehicleId)) {
            throw new ResourceNotFoundException("Vehicle document not found for the specified vehicle.");
        }
        SupabaseStorageService storage = requireConfiguredStorage();
        SupabaseStorageService.StoredObjectData data = storage.downloadObject(doc.getStorageBucket(), doc.getStoragePath());
        String mime = normalizePreviewMimeType(doc.getMimeType() != null ? doc.getMimeType() : data.contentType(), doc.getStoragePath());
        String fileName = extractSafeFileName(doc.getStoragePath(), doc.getDocumentType().name(), mime);
        return new DocumentFilePayload(data.bytes(), mime, fileName);
    }

    private SupabaseStorageService requireConfiguredStorage() {
        SupabaseStorageService storage = storageServiceProvider != null ? storageServiceProvider.getIfAvailable() : null;
        if (storage == null || !storage.isConfigured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "STORAGE_NOT_CONFIGURED",
                    "Supabase Storage is not configured. Set SUPABASE_URL, SUPABASE_SERVICE_ROLE_KEY, and SUPABASE_STORAGE_BUCKET."
            );
        }
        return storage;
    }

    private String resolveDriverName(UUID driverId) {
        if (driverId == null) return null;
        return requireDriverRepository().findById(driverId)
                .map(d -> findProfile(d.getUserId()))
                .map(Profile::getFullName)
                .orElse(null);
    }

    static String normalizePreviewMimeType(String mimeType, String storagePath) {
        String candidate = mimeType == null ? "" : mimeType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if ("application/pdf".equals(candidate)) return "application/pdf";
        if ("image/png".equals(candidate)) return "image/png";
        if ("image/jpeg".equals(candidate) || "image/jpg".equals(candidate)) return "image/jpeg";
        String pathLower = storagePath == null ? "" : storagePath.toLowerCase(Locale.ROOT);
        if (pathLower.endsWith(".pdf")) return "application/pdf";
        if (pathLower.endsWith(".png")) return "image/png";
        if (pathLower.endsWith(".jpg") || pathLower.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    static String extractSafeFileName(String storagePath, String fallbackBase, String mimeType) {
        String raw = fallbackBase;
        if (storagePath != null && !storagePath.isBlank()) {
            int idx = storagePath.lastIndexOf('/');
            raw = idx >= 0 && idx < storagePath.length() - 1 ? storagePath.substring(idx + 1) : storagePath;
        }
        String sanitized = raw.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (sanitized.isBlank()) {
            sanitized = "document";
        }
        if (!sanitized.contains(".")) {
            String ext = switch (normalizePreviewMimeType(mimeType, storagePath)) {
                case "application/pdf" -> ".pdf";
                case "image/png" -> ".png";
                case "image/jpeg" -> ".jpg";
                default -> "";
            };
            sanitized = sanitized + ext;
        }
        return sanitized;
    }

    private String validateDecisionAndReason(AdminReviewRequest request) {
        KycStatus decision = request.status();
        if (decision != KycStatus.APPROVED && decision != KycStatus.REJECTED) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REVIEW_DECISION",
                    "Review decision must be APPROVED or REJECTED."
            );
        }
        String trimmedReason = request.reason() != null ? request.reason().trim() : null;
        if (decision == KycStatus.REJECTED && (trimmedReason == null || trimmedReason.length() < 5)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REJECTION_REASON",
                    "Rejection reason must contain at least 5 characters."
            );
        }
        return trimmedReason != null && !trimmedReason.isEmpty() ? trimmedReason : null;
    }

    private UUID requireAdminReviewerId(Authentication authentication) {
        if (!SecurityUtils.hasRole(authentication, RoleName.SUPER_ADMIN)) {
            throw new ForbiddenException("Only SUPER_ADMIN can perform verification reviews.");
        }
        String subject = SecurityUtils.getCurrentUserId(authentication);
        if (subject == null || subject.isBlank()) {
            throw new ForbiddenException("Authenticated reviewer identity is missing.");
        }
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException ex) {
            throw new ForbiddenException("Authenticated reviewer subject is not a valid UUID.");
        }
    }

    private DriverProfile requireDriver(UUID driverId) {
        return requireDriverRepository().findById(driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver profile not found."));
    }

    private Vehicle requireVehicle(UUID vehicleId) {
        return requireVehicleRepository().findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found."));
    }

    private Profile findProfile(UUID userId) {
        ProfileRepository repo = profileRepositoryProvider.getIfAvailable();
        return repo != null ? repo.findById(userId).orElse(null) : null;
    }

    private DriverProfileRepository requireDriverRepository() {
        return driverRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile.");
        });
    }

    private DriverDocumentRepository requireDriverDocRepository() {
        return driverDocRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile.");
        });
    }

    private DriverVerificationRepository requireDriverVerificationRepository() {
        return driverVerificationRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile.");
        });
    }

    private VehicleRepository requireVehicleRepository() {
        return vehicleRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile.");
        });
    }

    private VehicleDocumentRepository requireVehicleDocRepository() {
        return vehicleDocRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile.");
        });
    }
}
