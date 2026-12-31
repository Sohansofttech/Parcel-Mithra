package com.logistics.platform;

import com.logistics.platform.admin.dto.AdminReviewRequest;
import com.logistics.platform.admin.service.AdminVerificationService;
import com.logistics.platform.auth.repository.ProfileRepository;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.driver.dto.DriverDocumentResponse;
import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.driver.entity.DriverAvailability;
import com.logistics.platform.driver.entity.DriverDocument;
import com.logistics.platform.driver.entity.DriverDocumentType;
import com.logistics.platform.driver.entity.DriverProfile;
import com.logistics.platform.driver.entity.DriverVerification;
import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.driver.mapper.DriverMapper;
import com.logistics.platform.driver.repository.DriverDocumentRepository;
import com.logistics.platform.driver.repository.DriverProfileRepository;
import com.logistics.platform.driver.repository.DriverVerificationRepository;
import com.logistics.platform.security.SupabaseJwtAuthenticationConverter;
import com.logistics.platform.vehicle.dto.VehicleDocumentResponse;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import com.logistics.platform.vehicle.entity.Vehicle;
import com.logistics.platform.vehicle.entity.VehicleDocument;
import com.logistics.platform.vehicle.entity.VehicleDocumentType;
import com.logistics.platform.vehicle.mapper.VehicleMapper;
import com.logistics.platform.vehicle.repository.VehicleDocumentRepository;
import com.logistics.platform.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminVerificationServiceTest {

    @Mock private DriverProfileRepository driverRepository;
    @Mock private DriverDocumentRepository driverDocRepository;
    @Mock private DriverVerificationRepository verificationRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private VehicleDocumentRepository vehicleDocRepository;
    @Mock private ProfileRepository profileRepository;

    private AdminVerificationService service;
    private UUID adminUserId;
    private Authentication adminAuth;
    private Authentication driverAuth;

    @BeforeEach
    void setUp() {
        service = new AdminVerificationService(
                providerOf(driverRepository),
                providerOf(driverDocRepository),
                providerOf(verificationRepository),
                providerOf(vehicleRepository),
                providerOf(vehicleDocRepository),
                providerOf(profileRepository),
                new DriverMapper(),
                new VehicleMapper()
        );
        adminUserId = UUID.randomUUID();
        SupabaseJwtAuthenticationConverter converter = new SupabaseJwtAuthenticationConverter();
        adminAuth = converter.convert(Jwt.withTokenValue("admin")
                .header("alg", "RS256")
                .subject(adminUserId.toString())
                .claim("app_metadata", Map.of("role", RoleName.SUPER_ADMIN.name()))
                .build());
        driverAuth = converter.convert(Jwt.withTokenValue("driver")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("app_metadata", Map.of("role", RoleName.DRIVER.name()))
                .build());
    }

    @Test
    void superAdminApprovesAndRejectsDriverKycWithAuditTrail() {
        UUID driverId = UUID.randomUUID();
        DriverProfile driver = new DriverProfile(UUID.randomUUID());
        driver.setId(driverId);
        driver.setKycStatus(KycStatus.PENDING);
        driver.setAvailabilityStatus(DriverAvailability.ONLINE);

        when(driverRepository.findById(driverId)).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verificationRepository.save(any(DriverVerification.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverDocRepository.findByDriverIdOrderByUpdatedAtDesc(driverId)).thenReturn(approvedMandatoryDocs(driverId));

        DriverProfileResponse approved = service.reviewDriverKyc(
                adminAuth, driverId, new AdminReviewRequest(KycStatus.APPROVED, "Verified DL & ID")
        );
        assertEquals(KycStatus.APPROVED, approved.kycStatus());

        ArgumentCaptor<DriverVerification> auditCaptor = ArgumentCaptor.forClass(DriverVerification.class);
        verify(verificationRepository).save(auditCaptor.capture());
        DriverVerification audit = auditCaptor.getValue();
        assertEquals(driverId, audit.getDriverId());
        assertNull(audit.getDocumentId());
        assertEquals(KycStatus.PENDING, audit.getPreviousStatus());
        assertEquals(KycStatus.APPROVED, audit.getNewStatus());
        assertEquals(adminUserId, audit.getReviewedBy());
        assertNotNull(audit.getReviewedAt());

        DriverProfileResponse rejected = service.reviewDriverKyc(
                adminAuth, driverId, new AdminReviewRequest(KycStatus.REJECTED, "Expired license scan")
        );
        assertEquals(KycStatus.REJECTED, rejected.kycStatus());
        assertEquals(DriverAvailability.OFFLINE, rejected.availabilityStatus());
    }

    @Test
    void finalDriverApprovalRequiresAllMandatoryDocuments() {
        UUID driverId = UUID.randomUUID();
        DriverProfile driver = new DriverProfile(UUID.randomUUID());
        driver.setId(driverId);
        driver.setKycStatus(KycStatus.PENDING);
        when(driverRepository.findById(driverId)).thenReturn(Optional.of(driver));
        when(driverDocRepository.findByDriverIdOrderByUpdatedAtDesc(driverId)).thenReturn(List.of());

        ApiException error = assertThrows(ApiException.class, () -> service.reviewDriverKyc(
                adminAuth, driverId, new AdminReviewRequest(KycStatus.APPROVED, null)));
        assertEquals("DRIVER_KYC_DOCUMENTS_INCOMPLETE", error.getErrorCode());
        org.mockito.Mockito.verify(driverRepository, org.mockito.Mockito.never()).save(any(DriverProfile.class));
    }

    @Test
    void superAdminReviewsDriverDocumentAndBlocksMismatchedOwnership() {
        UUID driverId = UUID.randomUUID();
        UUID docId = UUID.randomUUID();
        DriverProfile driver = new DriverProfile(UUID.randomUUID());
        driver.setId(driverId);

        DriverDocument doc = new DriverDocument();
        doc.setId(docId);
        doc.setDriverId(driverId);
        doc.setVerificationStatus(KycStatus.PENDING);

        when(driverRepository.findById(driverId)).thenReturn(Optional.of(driver));
        when(driverDocRepository.findById(docId)).thenReturn(Optional.of(doc));
        when(driverDocRepository.save(any(DriverDocument.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verificationRepository.save(any(DriverVerification.class))).thenAnswer(inv -> inv.getArgument(0));

        DriverDocumentResponse res = service.reviewDriverDocument(
                adminAuth, driverId, docId, new AdminReviewRequest(KycStatus.REJECTED, "Blurry photo")
        );
        assertEquals(KycStatus.REJECTED, res.verificationStatus());
        assertEquals("Blurry photo", res.rejectionReason());
        assertNotNull(res.reviewedAt());

        ArgumentCaptor<DriverVerification> auditCaptor = ArgumentCaptor.forClass(DriverVerification.class);
        verify(verificationRepository).save(auditCaptor.capture());
        assertEquals(docId, auditCaptor.getValue().getDocumentId());

        // Mismatched driverId -> ForbiddenException
        UUID otherDriverId = UUID.randomUUID();
        DriverProfile otherDriver = new DriverProfile(UUID.randomUUID());
        otherDriver.setId(otherDriverId);
        when(driverRepository.findById(otherDriverId)).thenReturn(Optional.of(otherDriver));
        assertThrows(ForbiddenException.class, () -> service.reviewDriverDocument(
                adminAuth, otherDriverId, docId, new AdminReviewRequest(KycStatus.APPROVED, null)
        ));
    }

    @Test
    void superAdminReviewsVehicleComplianceAndDocuments() {
        UUID vehicleId = UUID.randomUUID();
        Vehicle vehicle = new Vehicle();
        vehicle.setId(vehicleId);
        vehicle.setDriverId(UUID.randomUUID());
        vehicle.setCategoryId(UUID.randomUUID());
        vehicle.setRegistrationNumber("KA-01-AB-4821");
        vehicle.setPayloadCapacityKg(new BigDecimal("25.00"));
        vehicle.setComplianceStatus(KycStatus.PENDING);
        vehicle.setAvailable(true);

        when(vehicleRepository.findById(vehicleId)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleResponse rejected = service.reviewVehicleCompliance(
                adminAuth, vehicleId, new AdminReviewRequest(KycStatus.REJECTED, "Insurance expired")
        );
        assertEquals(KycStatus.REJECTED, rejected.complianceStatus());
        assertFalse(rejected.isAvailable());

        UUID docId = UUID.randomUUID();
        VehicleDocument doc = new VehicleDocument();
        doc.setId(docId);
        doc.setVehicleId(vehicleId);
        doc.setDocumentType(VehicleDocumentType.RC);
        doc.setVerificationStatus(KycStatus.PENDING);

        when(vehicleDocRepository.findById(docId)).thenReturn(Optional.of(doc));
        when(vehicleDocRepository.save(any(VehicleDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleDocumentResponse docRes = service.reviewVehicleDocument(
                adminAuth, vehicleId, docId, new AdminReviewRequest(KycStatus.APPROVED, null)
        );
        assertEquals(KycStatus.APPROVED, docRes.verificationStatus());
        assertNull(docRes.rejectionReason());
        assertNotNull(docRes.reviewedAt());

        VehicleDocument insurance = new VehicleDocument();
        insurance.setId(UUID.randomUUID());
        insurance.setVehicleId(vehicleId);
        insurance.setDocumentType(VehicleDocumentType.INSURANCE);
        insurance.setVerificationStatus(KycStatus.APPROVED);
        when(vehicleDocRepository.findByVehicleIdOrderByUpdatedAtDesc(vehicleId)).thenReturn(List.of(doc, insurance));
        VehicleResponse approved = service.reviewVehicleCompliance(
                adminAuth, vehicleId, new AdminReviewRequest(KycStatus.APPROVED, null));
        assertEquals(KycStatus.APPROVED, approved.complianceStatus());
        assertEquals(adminUserId, approved.complianceReviewedBy());
        assertNotNull(approved.complianceReviewedAt());
    }

    @Test
    void rejectsInvalidDecisionsShortReasonsRepeatedStatesAndNonAdmin() {
        UUID driverId = UUID.randomUUID();

        assertThrows(ForbiddenException.class, () -> service.listPendingDrivers(driverAuth));

        ApiException badDecision = assertThrows(ApiException.class, () -> service.reviewDriverKyc(
                adminAuth, driverId, new AdminReviewRequest(KycStatus.PENDING, null)
        ));
        assertEquals(HttpStatus.BAD_REQUEST, badDecision.getStatus());

        ApiException shortReason = assertThrows(ApiException.class, () -> service.reviewDriverKyc(
                adminAuth, driverId, new AdminReviewRequest(KycStatus.REJECTED, "bad")
        ));
        assertEquals("INVALID_REJECTION_REASON", shortReason.getErrorCode());

        DriverProfile driver = new DriverProfile(UUID.randomUUID());
        driver.setId(driverId);
        driver.setKycStatus(KycStatus.APPROVED);
        when(driverRepository.findById(driverId)).thenReturn(Optional.of(driver));
        when(driverDocRepository.findByDriverIdOrderByUpdatedAtDesc(driverId)).thenReturn(approvedMandatoryDocs(driverId));

        ApiException repeated = assertThrows(ApiException.class, () -> service.reviewDriverKyc(
                adminAuth, driverId, new AdminReviewRequest(KycStatus.APPROVED, null)
        ));
        assertEquals(HttpStatus.CONFLICT, repeated.getStatus());
    }

    private static List<DriverDocument> approvedMandatoryDocs(UUID driverId) {
        return List.of(DriverDocumentType.AADHAAR_MASKED, DriverDocumentType.DRIVING_LICENSE_FRONT,
                        DriverDocumentType.SELFIE_LIVE, DriverDocumentType.BANK_PROOF)
                .stream().map(type -> {
                    DriverDocument document = new DriverDocument();
                    document.setDriverId(driverId);
                    document.setDocumentType(type);
                    document.setVerificationStatus(KycStatus.APPROVED);
                    return document;
                }).toList();
    }

    @Test
    void reviewMethodsAreTransactionalAndPropagateAuditFailuresForRollback() throws NoSuchMethodException {
        Method kycMethod = AdminVerificationService.class.getMethod(
                "reviewDriverKyc", Authentication.class, UUID.class, AdminReviewRequest.class
        );
        assertNotNull(kycMethod.getAnnotation(Transactional.class));

        UUID driverId = UUID.randomUUID();
        DriverProfile driver = new DriverProfile(UUID.randomUUID());
        driver.setId(driverId);
        driver.setKycStatus(KycStatus.PENDING);

        when(driverRepository.findById(driverId)).thenReturn(Optional.of(driver));
        when(driverDocRepository.findByDriverIdOrderByUpdatedAtDesc(driverId)).thenReturn(approvedMandatoryDocs(driverId));
        when(driverRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verificationRepository.save(any(DriverVerification.class)))
                .thenThrow(new RuntimeException("Simulated DB audit insert failure"));

        assertThrows(RuntimeException.class, () -> service.reviewDriverKyc(
                adminAuth, driverId, new AdminReviewRequest(KycStatus.APPROVED, null)
        ));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> providerOf(T instance) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        lenient().when(provider.getIfAvailable(any())).thenReturn(instance);
        lenient().when(provider.getIfAvailable()).thenReturn(instance);
        return provider;
    }
}
