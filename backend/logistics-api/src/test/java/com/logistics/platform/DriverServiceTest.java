package com.logistics.platform;

import com.logistics.platform.auth.entity.Profile;
import com.logistics.platform.auth.repository.ProfileRepository;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.driver.dto.CreateDriverDocumentRequest;
import com.logistics.platform.driver.dto.DriverDocumentResponse;
import com.logistics.platform.driver.dto.DriverOnboardingRequest;
import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.driver.dto.UpdateDriverAvailabilityRequest;
import com.logistics.platform.driver.entity.DriverAvailability;
import com.logistics.platform.driver.entity.DriverDocument;
import com.logistics.platform.driver.entity.DriverDocumentType;
import com.logistics.platform.driver.entity.DriverProfile;
import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.driver.mapper.DriverMapper;
import com.logistics.platform.driver.repository.DriverDocumentRepository;
import com.logistics.platform.driver.repository.DriverProfileRepository;
import com.logistics.platform.driver.service.DriverService;
import com.logistics.platform.security.SupabaseJwtAuthenticationConverter;
import com.logistics.platform.storage.SignedDownloadUrlResponse;
import com.logistics.platform.storage.SupabaseStorageProperties;
import com.logistics.platform.storage.SupabaseStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DriverServiceTest {

    @Mock
    private DriverProfileRepository driverRepository;
    @Mock
    private DriverDocumentRepository documentRepository;
    @Mock
    private ProfileRepository profileRepository;

    private DriverService driverService;
    private UUID userId;
    private UUID driverId;
    private Authentication driverAuth;

    @BeforeEach
    void setUp() {
        SupabaseStorageService storageService = new SupabaseStorageService(new SupabaseStorageProperties());
        driverService = new DriverService(
                providerOf(driverRepository),
                providerOf(documentRepository),
                providerOf(profileRepository),
                storageService,
                new DriverMapper()
        );
        userId = UUID.randomUUID();
        driverId = UUID.randomUUID();

        Jwt jwt = Jwt.withTokenValue("mock-jwt")
                .header("alg", "RS256")
                .subject(userId.toString())
                .claim("app_metadata", Map.of("role", RoleName.DRIVER.name()))
                .build();
        driverAuth = new SupabaseJwtAuthenticationConverter().convert(jwt);
    }

    @Test
    void getMyProfileCombinesDriverAndReadOnlyProfile() {
        Profile profile = mock(Profile.class);
        when(profile.getFullName()).thenReturn("Mahesh Gowda");
        when(profile.getEmail()).thenReturn("mahesh@parcelmithra.in");
        when(profile.getPhone()).thenReturn("+919740054321");
        when(profile.getAccountStatus()).thenReturn("ACTIVE");

        DriverProfile driver = new DriverProfile(userId);
        driver.setId(driverId);
        driver.setKycStatus(KycStatus.APPROVED);
        driver.setOperatingCity("Bengaluru");

        when(profileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(driverRepository.findByUserId(userId)).thenReturn(Optional.of(driver));

        DriverProfileResponse response = driverService.getMyProfile(driverAuth);

        assertEquals(driverId, response.id());
        assertEquals("Mahesh Gowda", response.fullName());
        assertEquals(KycStatus.APPROVED, response.kycStatus());
    }

    @Test
    void submitOnboardingSetsPendingAndNeverSelfApproves() {
        DriverProfile driver = new DriverProfile(userId);
        driver.setId(driverId);
        driver.setKycStatus(KycStatus.NOT_SUBMITTED);

        when(profileRepository.findById(userId)).thenReturn(Optional.empty());
        when(driverRepository.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(driverRepository.existsByLicenseNumberAndUserIdNot("KA03-20210045892", userId)).thenReturn(false);
        when(driverRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        DriverOnboardingRequest request = new DriverOnboardingRequest(
                "ka03-20210045892",
                LocalDate.now().plusYears(3),
                "Bengaluru"
        );

        DriverProfileResponse response = driverService.submitOnboarding(driverAuth, request);

        assertEquals("KA03-20210045892", response.licenseNumber());
        assertEquals(KycStatus.PENDING, response.kycStatus());
    }

    @Test
    void updateAvailabilityBlocksOnlineUntilKycApproved() {
        DriverProfile driver = new DriverProfile(userId);
        driver.setId(driverId);
        driver.setKycStatus(KycStatus.PENDING);

        when(profileRepository.findById(userId)).thenReturn(Optional.empty());
        when(driverRepository.findByUserId(userId)).thenReturn(Optional.of(driver));

        assertThrows(ForbiddenException.class, () -> driverService.updateAvailability(
                driverAuth, new UpdateDriverAvailabilityRequest(DriverAvailability.ONLINE)
        ));

        assertThrows(ApiException.class, () -> driverService.updateAvailability(
                driverAuth, new UpdateDriverAvailabilityRequest(DriverAvailability.ON_TRIP)
        ));

        driver.setKycStatus(KycStatus.APPROVED);
        when(driverRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));
        DriverProfileResponse online = driverService.updateAvailability(
                driverAuth, new UpdateDriverAvailabilityRequest(DriverAvailability.ONLINE)
        );
        assertEquals(DriverAvailability.ONLINE, online.availabilityStatus());
    }

    @Test
    void registerDocumentUsesPrivateBucketAndPendingStatus() {
        DriverProfile driver = new DriverProfile(userId);
        driver.setId(driverId);

        when(profileRepository.findById(userId)).thenReturn(Optional.empty());
        when(driverRepository.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(documentRepository.save(any(DriverDocument.class))).thenAnswer(inv -> {
            DriverDocument doc = inv.getArgument(0);
            doc.setId(UUID.randomUUID());
            return doc;
        });

        CreateDriverDocumentRequest request = new CreateDriverDocumentRequest(
                DriverDocumentType.DRIVING_LICENSE_FRONT,
                "dl_front.pdf",
                "application/pdf",
                245760L,
                LocalDate.now().plusYears(2)
        );

        DriverDocumentResponse response = driverService.registerDocument(driverAuth, request);

        assertEquals("driver-documents", response.storageBucket());
        assertEquals(KycStatus.PENDING, response.verificationStatus());
        assertTrue(response.storagePath().startsWith("drivers/" + driverId + "/DRIVING_LICENSE_FRONT/"));
        assertNull(response.signedUploadUrl());
    }

    @Test
    void getDocumentDownloadUrlEnforcesOwnershipAndStorageAvailability() {
        UUID docId = UUID.randomUUID();
        DriverProfile driver = new DriverProfile(userId);
        driver.setId(driverId);

        DriverDocument ownDoc = new DriverDocument();
        ownDoc.setId(docId);
        ownDoc.setDriverId(driverId);
        ownDoc.setStorageBucket("driver-documents");
        ownDoc.setStoragePath("drivers/" + driverId + "/PAN_CARD/pan.pdf");

        when(documentRepository.findById(docId)).thenReturn(Optional.of(ownDoc));
        when(driverRepository.findByUserId(userId)).thenReturn(Optional.of(driver));

        // Storage not configured -> 503 STORAGE_NOT_CONFIGURED
        ApiException notConfigured = assertThrows(ApiException.class,
                () -> driverService.getDocumentDownloadUrl(driverAuth, docId));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, notConfigured.getStatus());
        assertEquals("STORAGE_NOT_CONFIGURED", notConfigured.getErrorCode());

        // Another driver's document -> 403 ForbiddenException
        UUID otherDocId = UUID.randomUUID();
        DriverDocument otherDoc = new DriverDocument();
        otherDoc.setId(otherDocId);
        otherDoc.setDriverId(UUID.randomUUID());
        when(documentRepository.findById(otherDocId)).thenReturn(Optional.of(otherDoc));
        assertThrows(ForbiddenException.class,
                () -> driverService.getDocumentDownloadUrl(driverAuth, otherDocId));

        // Configured storage -> signed URL generated for owner and SUPER_ADMIN
        SupabaseStorageService mockStorage = mock(SupabaseStorageService.class);
        when(mockStorage.isConfigured()).thenReturn(true);
        when(mockStorage.getSignedUrlTtlSeconds()).thenReturn(300);
        when(mockStorage.createSignedDownloadUrl("driver-documents", ownDoc.getStoragePath()))
                .thenReturn("https://example.supabase.co/storage/v1/object/sign/driver-documents/token");

        DriverService configuredService = new DriverService(
                providerOf(driverRepository),
                providerOf(documentRepository),
                providerOf(profileRepository),
                mockStorage,
                new DriverMapper()
        );

        SignedDownloadUrlResponse ownerRes = configuredService.getDocumentDownloadUrl(driverAuth, docId);
        assertEquals(300, ownerRes.expiresInSeconds());
        assertTrue(ownerRes.signedUrl().contains("/object/sign/"));

        Authentication adminAuth = new SupabaseJwtAuthenticationConverter().convert(
                Jwt.withTokenValue("admin-jwt")
                        .header("alg", "RS256")
                        .subject(UUID.randomUUID().toString())
                        .claim("app_metadata", Map.of("role", RoleName.SUPER_ADMIN.name()))
                        .build()
        );
        SignedDownloadUrlResponse adminRes = configuredService.getDocumentDownloadUrl(adminAuth, docId);
        assertEquals(docId, adminRes.documentId());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> providerOf(T instance) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        lenient().when(provider.getIfAvailable(any())).thenReturn(instance);
        lenient().when(provider.getIfAvailable()).thenReturn(instance);
        return provider;
    }
}
