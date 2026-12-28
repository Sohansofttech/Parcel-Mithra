package com.logistics.platform.vehicle.service;

import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.entity.DriverProfile;
import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.driver.repository.DriverProfileRepository;
import com.logistics.platform.security.SecurityUtils;
import com.logistics.platform.storage.SignedDownloadUrlResponse;
import com.logistics.platform.storage.SupabaseStorageService;
import com.logistics.platform.vehicle.dto.CreateVehicleDocumentRequest;
import com.logistics.platform.vehicle.dto.VehicleCategoryResponse;
import com.logistics.platform.vehicle.dto.VehicleDocumentResponse;
import com.logistics.platform.vehicle.dto.VehicleRequest;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import com.logistics.platform.vehicle.entity.Vehicle;
import com.logistics.platform.vehicle.entity.VehicleCategory;
import com.logistics.platform.vehicle.entity.VehicleDocument;
import com.logistics.platform.vehicle.mapper.VehicleMapper;
import com.logistics.platform.vehicle.repository.VehicleCategoryRepository;
import com.logistics.platform.vehicle.repository.VehicleDocumentRepository;
import com.logistics.platform.vehicle.repository.VehicleRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class VehicleService {

    private static final String VEHICLE_DOCS_BUCKET = "vehicle-documents";

    private final ObjectProvider<VehicleRepository> vehicleRepositoryProvider;
    private final ObjectProvider<VehicleCategoryRepository> categoryRepositoryProvider;
    private final ObjectProvider<VehicleDocumentRepository> documentRepositoryProvider;
    private final ObjectProvider<DriverProfileRepository> driverRepositoryProvider;
    private final SupabaseStorageService storageService;
    private final VehicleMapper mapper;

    public VehicleService(
            ObjectProvider<VehicleRepository> vehicleRepositoryProvider,
            ObjectProvider<VehicleCategoryRepository> categoryRepositoryProvider,
            ObjectProvider<VehicleDocumentRepository> documentRepositoryProvider,
            ObjectProvider<DriverProfileRepository> driverRepositoryProvider,
            SupabaseStorageService storageService,
            VehicleMapper mapper
    ) {
        this.vehicleRepositoryProvider = vehicleRepositoryProvider;
        this.categoryRepositoryProvider = categoryRepositoryProvider;
        this.documentRepositoryProvider = documentRepositoryProvider;
        this.driverRepositoryProvider = driverRepositoryProvider;
        this.storageService = storageService;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<VehicleCategoryResponse> listActiveCategories() {
        return requireCategoryRepository()
                .findByIsActiveTrueOrderBySortOrderAsc()
                .stream()
                .map(mapper::toCategoryResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> listVehicles(Authentication authentication) {
        if (SecurityUtils.hasRole(authentication, RoleName.SUPER_ADMIN)) {
            return requireVehicleRepository().findAll().stream()
                    .map(mapper::toVehicleResponse)
                    .toList();
        }
        DriverProfile driver = requireCurrentDriver(authentication);
        return requireVehicleRepository().findByDriverIdOrderByCreatedAtDesc(driver.getId())
                .stream()
                .map(mapper::toVehicleResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public VehicleResponse getVehicle(Authentication authentication, UUID vehicleId) {
        Vehicle vehicle = requireVehicle(vehicleId);
        assertVehicleOwnerOrAdmin(authentication, vehicle);
        return mapper.toVehicleResponse(vehicle);
    }

    @Transactional
    public VehicleResponse registerVehicle(Authentication authentication, VehicleRequest request) {
        DriverProfile driver = requireCurrentDriver(authentication);
        VehicleCategory category = requireActiveCategory(request.categoryId());

        if (request.payloadCapacityKg().compareTo(category.getMaxPayloadKg()) > 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "PAYLOAD_EXCEEDS_CATEGORY",
                    "Payload capacity exceeds the selected category maximum (" + category.getMaxPayloadKg() + " kg)."
            );
        }

        String normalizedReg = request.registrationNumber().trim().toUpperCase(Locale.ROOT);
        if (requireVehicleRepository().existsByRegistrationNumber(normalizedReg)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_REGISTRATION_NUMBER",
                    "A vehicle with registration number " + normalizedReg + " is already registered."
            );
        }

        Vehicle vehicle = new Vehicle();
        vehicle.setDriverId(driver.getId());
        vehicle.setCategoryId(category.getId());
        vehicle.setRegistrationNumber(normalizedReg);
        vehicle.setMake(trimToNull(request.make()));
        vehicle.setModel(trimToNull(request.model()));
        vehicle.setManufactureYear(request.manufactureYear());
        vehicle.setPayloadCapacityKg(request.payloadCapacityKg());
        // Compliance starts as PENDING; drivers cannot self-approve or mark available before approval
        vehicle.setComplianceStatus(KycStatus.PENDING);
        vehicle.setAvailable(false);
        vehicle.setActive(true);

        return mapper.toVehicleResponse(requireVehicleRepository().save(vehicle));
    }

    @Transactional
    public VehicleResponse updateVehicle(
            Authentication authentication,
            UUID vehicleId,
            VehicleRequest request
    ) {
        Vehicle vehicle = requireVehicle(vehicleId);
        assertVehicleOwnerOrAdmin(authentication, vehicle);

        VehicleCategory category = requireActiveCategory(request.categoryId());
        if (request.payloadCapacityKg().compareTo(category.getMaxPayloadKg()) > 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "PAYLOAD_EXCEEDS_CATEGORY",
                    "Payload capacity exceeds the selected category maximum (" + category.getMaxPayloadKg() + " kg)."
            );
        }

        String normalizedReg = request.registrationNumber().trim().toUpperCase(Locale.ROOT);
        if (requireVehicleRepository().existsByRegistrationNumberAndIdNot(normalizedReg, vehicleId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_REGISTRATION_NUMBER",
                    "A vehicle with registration number " + normalizedReg + " is already registered."
            );
        }

        vehicle.setCategoryId(category.getId());
        vehicle.setRegistrationNumber(normalizedReg);
        vehicle.setMake(trimToNull(request.make()));
        vehicle.setModel(trimToNull(request.model()));
        vehicle.setManufactureYear(request.manufactureYear());
        vehicle.setPayloadCapacityKg(request.payloadCapacityKg());

        if (request.isAvailable() != null) {
            if (Boolean.TRUE.equals(request.isAvailable())
                    && vehicle.getComplianceStatus() != KycStatus.APPROVED) {
                throw new ForbiddenException("Vehicle compliance must be approved before marking available.");
            }
            vehicle.setAvailable(request.isAvailable());
        }

        return mapper.toVehicleResponse(requireVehicleRepository().save(vehicle));
    }

    @Transactional(readOnly = true)
    public List<VehicleDocumentResponse> listDocuments(Authentication authentication, UUID vehicleId) {
        Vehicle vehicle = requireVehicle(vehicleId);
        assertVehicleOwnerOrAdmin(authentication, vehicle);
        return requireDocumentRepository().findByVehicleIdOrderByUpdatedAtDesc(vehicle.getId())
                .stream()
                .map(doc -> mapper.toDocumentResponse(doc, null))
                .toList();
    }

    @Transactional
    public VehicleDocumentResponse registerDocument(
            Authentication authentication,
            UUID vehicleId,
            CreateVehicleDocumentRequest request
    ) {
        Vehicle vehicle = requireVehicle(vehicleId);
        assertVehicleOwnerOrAdmin(authentication, vehicle);

        String uniqueFileName = UUID.randomUUID() + "-" + sanitizeFileName(request.fileName());
        String objectPath = storageService.buildVehicleDocumentPath(
                vehicle.getId().toString(),
                request.documentType().name(),
                uniqueFileName
        );

        VehicleDocument doc = new VehicleDocument();
        doc.setVehicleId(vehicle.getId());
        doc.setDocumentType(request.documentType());
        doc.setStorageBucket(VEHICLE_DOCS_BUCKET);
        doc.setStoragePath(objectPath);
        doc.setMimeType(request.mimeType().trim());
        doc.setFileSizeBytes(request.fileSizeBytes());
        doc.setExpiryDate(request.expiryDate());
        // Drivers cannot self-approve vehicle documents
        doc.setVerificationStatus(KycStatus.PENDING);
        doc.setReviewedBy(null);
        doc.setReviewedAt(null);
        doc.setRejectionReason(null);

        VehicleDocument saved = requireDocumentRepository().save(doc);

        String signedUploadUrl = storageService.isConfigured()
                ? storageService.createSignedUploadUrl(VEHICLE_DOCS_BUCKET, objectPath)
                : null;

        return mapper.toDocumentResponse(saved, signedUploadUrl);
    }

    @Transactional(readOnly = true)
    public SignedDownloadUrlResponse getDocumentDownloadUrl(
            Authentication authentication,
            UUID vehicleId,
            UUID documentId
    ) {
        Vehicle vehicle = requireVehicle(vehicleId);
        assertVehicleOwnerOrAdmin(authentication, vehicle);

        VehicleDocument doc = requireDocumentRepository().findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle document not found."));

        if (!doc.getVehicleId().equals(vehicle.getId())) {
            throw new ForbiddenException("Document does not belong to the specified vehicle.");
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

    private void assertVehicleOwnerOrAdmin(Authentication authentication, Vehicle vehicle) {
        if (SecurityUtils.hasRole(authentication, RoleName.SUPER_ADMIN)) {
            return;
        }
        DriverProfile driver = requireCurrentDriver(authentication);
        if (!vehicle.getDriverId().equals(driver.getId())) {
            throw new ForbiddenException("You do not have permission to access this vehicle.");
        }
    }

    private DriverProfile requireCurrentDriver(Authentication authentication) {
        UUID userId = requireCurrentUserId(authentication);
        return requireDriverRepository().findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver profile not found for authenticated user."));
    }

    private Vehicle requireVehicle(UUID vehicleId) {
        return requireVehicleRepository().findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found."));
    }

    private VehicleCategory requireActiveCategory(UUID categoryId) {
        return requireCategoryRepository().findByIdAndIsActiveTrue(categoryId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_VEHICLE_CATEGORY",
                        "Vehicle category does not exist or is inactive."
                ));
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

    private VehicleRepository requireVehicleRepository() {
        return vehicleRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile.");
        });
    }

    private VehicleCategoryRepository requireCategoryRepository() {
        return categoryRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile.");
        });
    }

    private VehicleDocumentRepository requireDocumentRepository() {
        return documentRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile.");
        });
    }

    private DriverProfileRepository requireDriverRepository() {
        return driverRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile.");
        });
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
