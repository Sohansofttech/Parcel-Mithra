package com.logistics.platform.driver.service;

import com.logistics.platform.auth.entity.Profile;
import com.logistics.platform.auth.repository.ProfileRepository;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.CreateDriverDocumentRequest;
import com.logistics.platform.driver.dto.DriverDocumentResponse;
import com.logistics.platform.driver.dto.DriverOnboardingRequest;
import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.driver.dto.UpdateDriverAvailabilityRequest;
import com.logistics.platform.driver.dto.UpdateDriverProfileRequest;
import com.logistics.platform.driver.entity.DriverAvailability;
import com.logistics.platform.driver.entity.DriverDocument;
import com.logistics.platform.driver.entity.DriverProfile;
import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.driver.mapper.DriverMapper;
import com.logistics.platform.driver.repository.DriverDocumentRepository;
import com.logistics.platform.driver.repository.DriverProfileRepository;
import com.logistics.platform.security.SecurityUtils;
import com.logistics.platform.storage.SignedDownloadUrlResponse;
import com.logistics.platform.storage.SupabaseStorageService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class DriverService {

    private static final String DRIVER_DOCS_BUCKET = "driver-documents";

    private final ObjectProvider<DriverProfileRepository> driverRepositoryProvider;
    private final ObjectProvider<DriverDocumentRepository> documentRepositoryProvider;
    private final ObjectProvider<ProfileRepository> profileRepositoryProvider;
    private final SupabaseStorageService storageService;
    private final DriverMapper mapper;

    public DriverService(
            ObjectProvider<DriverProfileRepository> driverRepositoryProvider,
            ObjectProvider<DriverDocumentRepository> documentRepositoryProvider,
            ObjectProvider<ProfileRepository> profileRepositoryProvider,
            SupabaseStorageService storageService,
            DriverMapper mapper
    ) {
        this.driverRepositoryProvider = driverRepositoryProvider;
        this.documentRepositoryProvider = documentRepositoryProvider;
        this.profileRepositoryProvider = profileRepositoryProvider;
        this.storageService = storageService;
        this.mapper = mapper;
    }

    @Transactional
    public DriverProfileResponse getMyProfile(Authentication authentication) {
        UUID userId = requireCurrentUserId(authentication);
        Profile profile = findProfile(userId);
        DriverProfile driver = getOrCreateDriver(userId, profile);
        SecurityUtils.assertOwnerOrAdmin(authentication, driver.getUserId().toString());
        return mapper.toProfileResponse(driver, profile);
    }

    @Transactional
    public DriverProfileResponse updateMyProfile(
            Authentication authentication,
            UpdateDriverProfileRequest request
    ) {
        UUID userId = requireCurrentUserId(authentication);
        Profile profile = findProfile(userId);
        DriverProfile driver = getOrCreateDriver(userId, profile);
        SecurityUtils.assertOwnerOrAdmin(authentication, driver.getUserId().toString());

        String license = trimToNull(request.licenseNumber());
        if (license != null) {
            String normalizedLicense = license.toUpperCase(Locale.ROOT);
            assertUniqueLicense(normalizedLicense, userId);
            driver.setLicenseNumber(normalizedLicense);
        }
        if (request.licenseExpiryDate() != null) {
            driver.setLicenseExpiryDate(request.licenseExpiryDate());
        }
        driver.setOperatingCity(request.operatingCity().trim());

        DriverProfile saved = requireDriverRepository().save(driver);
        com.logistics.platform.events.OperationalEventService.emit(
                com.logistics.platform.events.OperationalEventRequest.info(
                        "driver:profile_updated:" + saved.getId() + ":" + System.currentTimeMillis(),
                        "DRIVER_PROFILE_UPDATED",
                        com.logistics.platform.events.AdminEventCategory.DRIVERS,
                        userId,
                        "DRIVER",
                        null,
                        "DRIVER",
                        saved.getId(),
                        "Driver Profile Updated",
                        "Driver " + (profile != null && profile.getFullName() != null ? profile.getFullName() : userId) + " updated profile (" + saved.getOperatingCity() + ").",
                        "/super-admin/drivers",
                        java.util.Map.of("driverId", saved.getId().toString())
                )
        );
        return mapper.toProfileResponse(saved, profile);
    }

    @Transactional
    public DriverProfileResponse submitOnboarding(
            Authentication authentication,
            DriverOnboardingRequest request
    ) {
        UUID userId = requireCurrentUserId(authentication);
        Profile profile = findProfile(userId);
        DriverProfile driver = getOrCreateDriver(userId, profile);
        SecurityUtils.assertOwnerOrAdmin(authentication, driver.getUserId().toString());

        String normalizedLicense = request.licenseNumber().trim().toUpperCase(Locale.ROOT);
        assertUniqueLicense(normalizedLicense, userId);

        driver.setLicenseNumber(normalizedLicense);
        driver.setLicenseExpiryDate(request.licenseExpiryDate());
        driver.setOperatingCity(request.operatingCity().trim());
        if (driver.getKycStatus() != KycStatus.APPROVED) {
            driver.setKycStatus(KycStatus.PENDING);
            driver.setAvailabilityStatus(DriverAvailability.OFFLINE);
        }

        DriverProfile saved = requireDriverRepository().save(driver);
        com.logistics.platform.events.OperationalEventService.emit(
                com.logistics.platform.events.OperationalEventRequest.info(
                        "driver:onboarding:" + saved.getId() + ":" + System.currentTimeMillis(),
                        "DRIVER_APPLICATION_SUBMITTED",
                        com.logistics.platform.events.AdminEventCategory.DRIVERS,
                        userId,
                        "CUSTOMER",
                        null,
                        "DRIVER",
                        saved.getId(),
                        "Driver Application Submitted — " + (profile != null && profile.getFullName() != null ? profile.getFullName() : userId),
                        (profile != null && profile.getFullName() != null ? profile.getFullName() : userId) + " submitted driver onboarding details (" + saved.getOperatingCity() + ").",
                        "/super-admin/kyc",
                        java.util.Map.of("driverId", saved.getId().toString(), "city", saved.getOperatingCity())
                )
        );
        return mapper.toProfileResponse(saved, profile);
    }

    @Transactional
    public DriverProfileResponse updateAvailability(
            Authentication authentication,
            UpdateDriverAvailabilityRequest request
    ) {
        UUID userId = requireCurrentUserId(authentication);
        Profile profile = findProfile(userId);
        DriverProfile driver = requireExistingDriver(userId, authentication);

        DriverAvailability next = request.availabilityStatus();
        if (next == DriverAvailability.ON_TRIP) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_AVAILABILITY_TRANSITION",
                    "ON_TRIP status is managed by active trip dispatch."
            );
        }
        if (next == DriverAvailability.ONLINE && driver.getKycStatus() != KycStatus.APPROVED) {
            throw new ForbiddenException("Driver KYC must be approved before going ONLINE.");
        }

        driver.setAvailabilityStatus(next);
        DriverProfile saved = requireDriverRepository().save(driver);
        com.logistics.platform.events.OperationalEventService.emit(
                com.logistics.platform.events.OperationalEventRequest.info(
                        "driver:availability:" + saved.getId() + ":" + next.name() + ":" + System.currentTimeMillis(),
                        "DRIVER_AVAILABILITY_CHANGED",
                        com.logistics.platform.events.AdminEventCategory.DRIVERS,
                        userId,
                        "DRIVER",
                        null,
                        "DRIVER",
                        saved.getId(),
                        "Driver Availability: " + next.name(),
                        "Driver " + (profile != null && profile.getFullName() != null ? profile.getFullName() : userId) + " changed availability to " + next.name() + ".",
                        "/super-admin/drivers",
                        java.util.Map.of("driverId", saved.getId().toString(), "availability", next.name())
                )
        );
        return mapper.toProfileResponse(saved, profile);
    }

    @Transactional(readOnly = true)
    public List<DriverDocumentResponse> getMyDocuments(Authentication authentication) {
        UUID userId = requireCurrentUserId(authentication);
        DriverProfile driver = requireExistingDriver(userId, authentication);
        return requireDocumentRepository()
                .findByDriverIdOrderByUpdatedAtDesc(driver.getId())
                .stream()
                .map(doc -> mapper.toDocumentResponse(doc, null))
                .toList();
    }

    @Transactional
    public DriverDocumentResponse registerDocument(
            Authentication authentication,
            CreateDriverDocumentRequest request
    ) {
        UUID userId = requireCurrentUserId(authentication);
        Profile profile = findProfile(userId);
        DriverProfile driver = getOrCreateDriver(userId, profile);
        SecurityUtils.assertOwnerOrAdmin(authentication, driver.getUserId().toString());

        String uniqueFileName = UUID.randomUUID() + "-" + sanitizeFileName(request.fileName());
        String objectPath = storageService.buildDriverDocumentPath(
                driver.getId().toString(),
                request.documentType().name(),
                uniqueFileName
        );

        DriverDocument doc = new DriverDocument();
        doc.setDriverId(driver.getId());
        doc.setDocumentType(request.documentType());
        doc.setStorageBucket(DRIVER_DOCS_BUCKET);
        doc.setStoragePath(objectPath);
        doc.setMimeType(request.mimeType().trim());
        doc.setFileSizeBytes(request.fileSizeBytes());
        doc.setExpiryDate(request.expiryDate());
        // Drivers cannot self-approve documents
        doc.setVerificationStatus(KycStatus.PENDING);
        doc.setReviewedBy(null);
        doc.setReviewedAt(null);
        doc.setRejectionReason(null);

        DriverDocument saved = requireDocumentRepository().save(doc);

        String signedUploadUrl = storageService.isConfigured()
                ? storageService.createSignedUploadUrl(DRIVER_DOCS_BUCKET, objectPath)
                : null;

        return mapper.toDocumentResponse(saved, signedUploadUrl);
    }

    @Transactional(readOnly = true)
    public SignedDownloadUrlResponse getDocumentDownloadUrl(Authentication authentication, UUID documentId) {
        DriverDocument doc = requireDocumentRepository().findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver document not found."));

        if (!SecurityUtils.hasRole(authentication, RoleName.SUPER_ADMIN)) {
            UUID userId = requireCurrentUserId(authentication);
            DriverProfile driver = requireExistingDriver(userId, authentication);
            if (!doc.getDriverId().equals(driver.getId())) {
                throw new ForbiddenException("You do not have permission to access this driver document.");
            }
        }

        if (!storageService.isConfigured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "STORAGE_NOT_CONFIGURED",
                    "Supabase Storage is not configured. Please configure storage credentials to download documents."
            );
        }

        String signedUrl = storageService.createSignedDownloadUrl(doc.getStorageBucket(), doc.getStoragePath());
        return new SignedDownloadUrlResponse(
                doc.getId(),
                doc.getStorageBucket(),
                doc.getStoragePath(),
                signedUrl,
                storageService.getSignedUrlTtlSeconds()
        );
    }

    private void assertUniqueLicense(String licenseNumber, UUID userId) {
        if (requireDriverRepository().existsByLicenseNumberAndUserIdNot(licenseNumber, userId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_LICENSE",
                    "Driving license number is already registered to another driver."
            );
        }
    }

    private Profile findProfile(UUID userId) {
        ProfileRepository repo = profileRepositoryProvider.getIfAvailable();
        return repo != null ? repo.findById(userId).orElse(null) : null;
    }

    private DriverProfile getOrCreateDriver(UUID userId, Profile profile) {
        DriverProfileRepository repo = requireDriverRepository();
        return repo.findByUserId(userId)
                .orElseGet(() -> {
                    if (profile == null) {
                        throw new ResourceNotFoundException("Profile not found for authenticated user.");
                    }
                    return repo.save(new DriverProfile(userId));
                });
    }

    private DriverProfile requireExistingDriver(UUID userId, Authentication authentication) {
        DriverProfile driver = requireDriverRepository().findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver profile not found."));
        SecurityUtils.assertOwnerOrAdmin(authentication, driver.getUserId().toString());
        return driver;
    }

    private DriverProfileRepository requireDriverRepository() {
        return driverRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile."
            );
        });
    }

    private DriverDocumentRepository requireDocumentRepository() {
        return documentRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile."
            );
        });
    }

    private UUID requireCurrentUserId(Authentication authentication) {
        String userId = SecurityUtils.getCurrentUserId(authentication);
        if (userId == null || userId.isBlank()) {
            throw new ForbiddenException("Authenticated user identity is missing.");
        }
        try {
            return UUID.fromString(userId);
        } catch (IllegalArgumentException ex) {
            throw new ForbiddenException("Authenticated user subject is not a valid UUID.");
        }
    }

    private String sanitizeFileName(String fileName) {
        String cleaned = fileName.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
        return cleaned.isEmpty() ? "document" : cleaned;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
