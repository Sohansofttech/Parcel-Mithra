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
import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.driver.mapper.DriverMapper;
import com.logistics.platform.driver.repository.DriverDocumentRepository;
import com.logistics.platform.driver.repository.DriverProfileRepository;
import com.logistics.platform.driver.repository.DriverVerificationRepository;
import com.logistics.platform.security.SecurityUtils;
import com.logistics.platform.vehicle.dto.VehicleDocumentResponse;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import com.logistics.platform.vehicle.entity.Vehicle;
import com.logistics.platform.vehicle.entity.VehicleDocument;
import com.logistics.platform.vehicle.mapper.VehicleMapper;
import com.logistics.platform.vehicle.repository.VehicleDocumentRepository;
import com.logistics.platform.vehicle.repository.VehicleRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AdminVerificationService {

    private final ObjectProvider<DriverProfileRepository> driverRepositoryProvider;
    private final ObjectProvider<DriverDocumentRepository> driverDocRepositoryProvider;
    private final ObjectProvider<DriverVerificationRepository> driverVerificationRepositoryProvider;
    private final ObjectProvider<VehicleRepository> vehicleRepositoryProvider;
    private final ObjectProvider<VehicleDocumentRepository> vehicleDocRepositoryProvider;
    private final ObjectProvider<ProfileRepository> profileRepositoryProvider;
    private final DriverMapper driverMapper;
    private final VehicleMapper vehicleMapper;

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
        this.driverRepositoryProvider = driverRepositoryProvider;
        this.driverDocRepositoryProvider = driverDocRepositoryProvider;
        this.driverVerificationRepositoryProvider = driverVerificationRepositoryProvider;
        this.vehicleRepositoryProvider = vehicleRepositoryProvider;
        this.vehicleDocRepositoryProvider = vehicleDocRepositoryProvider;
        this.profileRepositoryProvider = profileRepositoryProvider;
        this.driverMapper = driverMapper;
        this.vehicleMapper = vehicleMapper;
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

        if (previousStatus == newStatus) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "ALREADY_IN_TARGET_STATUS",
                    "Driver KYC is already " + newStatus + "."
            );
        }

        driver.setKycStatus(newStatus);
        if (newStatus != KycStatus.APPROVED) {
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
        requireAdminReviewerId(authentication);
        validateDecisionAndReason(request);

        Vehicle vehicle = requireVehicle(vehicleId);
        KycStatus previousStatus = vehicle.getComplianceStatus();
        KycStatus newStatus = request.status();
        if (previousStatus == newStatus) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "ALREADY_IN_TARGET_STATUS",
                    "Vehicle compliance is already " + newStatus + "."
            );
        }

        vehicle.setComplianceStatus(newStatus);
        if (newStatus == KycStatus.REJECTED) {
            vehicle.setAvailable(false);
        }
        return vehicleMapper.toVehicleResponse(requireVehicleRepository().save(vehicle));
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
