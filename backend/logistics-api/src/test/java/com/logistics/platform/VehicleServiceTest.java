package com.logistics.platform;

import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.driver.entity.DriverProfile;
import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.driver.repository.DriverProfileRepository;
import com.logistics.platform.security.SupabaseJwtAuthenticationConverter;
import com.logistics.platform.storage.SignedDownloadUrlResponse;
import com.logistics.platform.storage.SupabaseStorageProperties;
import com.logistics.platform.storage.SupabaseStorageService;
import com.logistics.platform.vehicle.dto.CreateVehicleDocumentRequest;
import com.logistics.platform.vehicle.dto.VehicleDocumentResponse;
import com.logistics.platform.vehicle.dto.VehicleRequest;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import com.logistics.platform.vehicle.entity.Vehicle;
import com.logistics.platform.vehicle.entity.VehicleCategory;
import com.logistics.platform.vehicle.entity.VehicleDocument;
import com.logistics.platform.vehicle.entity.VehicleDocumentType;
import com.logistics.platform.vehicle.mapper.VehicleMapper;
import com.logistics.platform.vehicle.repository.VehicleCategoryRepository;
import com.logistics.platform.vehicle.repository.VehicleDocumentRepository;
import com.logistics.platform.vehicle.repository.VehicleRepository;
import com.logistics.platform.vehicle.service.VehicleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VehicleServiceTest {

    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private VehicleCategoryRepository categoryRepository;
    @Mock
    private VehicleDocumentRepository documentRepository;
    @Mock
    private DriverProfileRepository driverRepository;

    private VehicleService vehicleService;
    private UUID driverUserId;
    private UUID driverId;
    private UUID categoryId;
    private Authentication driverAuth;
    private Authentication adminAuth;
    private DriverProfile driverProfile;
    private VehicleCategory activeCategory;

    @BeforeEach
    void setUp() {
        SupabaseStorageService storageService = new SupabaseStorageService(new SupabaseStorageProperties());
        vehicleService = new VehicleService(
                providerOf(vehicleRepository),
                providerOf(categoryRepository),
                providerOf(documentRepository),
                providerOf(driverRepository),
                storageService,
                new VehicleMapper()
        );

        driverUserId = UUID.randomUUID();
        driverId = UUID.randomUUID();
        categoryId = UUID.randomUUID();

        driverProfile = new DriverProfile(driverUserId);
        driverProfile.setId(driverId);

        activeCategory = mock(VehicleCategory.class);
        lenient().when(activeCategory.getId()).thenReturn(categoryId);
        lenient().when(activeCategory.getMaxPayloadKg()).thenReturn(new BigDecimal("30.00"));

        SupabaseJwtAuthenticationConverter converter = new SupabaseJwtAuthenticationConverter();
        driverAuth = converter.convert(Jwt.withTokenValue("t1")
                .header("alg", "RS256")
                .subject(driverUserId.toString())
                .claim("app_metadata", Map.of("role", RoleName.DRIVER.name()))
                .build());
        adminAuth = converter.convert(Jwt.withTokenValue("t2")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("app_metadata", Map.of("role", RoleName.SUPER_ADMIN.name()))
                .build());
    }

    @Test
    void registerVehicleSucceedsWithPendingCompliance() {
        when(driverRepository.findByUserId(driverUserId)).thenReturn(Optional.of(driverProfile));
        when(categoryRepository.findByIdAndIsActiveTrue(categoryId)).thenReturn(Optional.of(activeCategory));
        when(vehicleRepository.existsByRegistrationNumber("KA-01-AB-4821")).thenReturn(false);
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> {
            Vehicle v = inv.getArgument(0);
            v.setId(UUID.randomUUID());
            return v;
        });

        VehicleRequest req = new VehicleRequest(
                categoryId, "ka-01-ab-4821", "Honda", "Activa 6G",
                (short) 2023, new BigDecimal("25.00"), true
        );

        VehicleResponse res = vehicleService.registerVehicle(driverAuth, req);

        assertEquals("KA-01-AB-4821", res.registrationNumber());
        assertEquals(KycStatus.PENDING, res.complianceStatus());
        assertFalse(res.isAvailable());
    }

    @Test
    void registerVehicleRejectsDuplicateRegistrationAndInvalidCategory() {
        when(driverRepository.findByUserId(driverUserId)).thenReturn(Optional.of(driverProfile));
        when(categoryRepository.findByIdAndIsActiveTrue(categoryId)).thenReturn(Optional.empty());

        VehicleRequest req = new VehicleRequest(
                categoryId, "KA-01-AB-4821", "Honda", "Activa", (short) 2022, new BigDecimal("20.00"), null
        );
        ApiException invalidCat = assertThrows(ApiException.class, () -> vehicleService.registerVehicle(driverAuth, req));
        assertEquals(HttpStatus.BAD_REQUEST, invalidCat.getStatus());

        when(categoryRepository.findByIdAndIsActiveTrue(categoryId)).thenReturn(Optional.of(activeCategory));
        when(vehicleRepository.existsByRegistrationNumber("KA-01-AB-4821")).thenReturn(true);

        ApiException dupReg = assertThrows(ApiException.class, () -> vehicleService.registerVehicle(driverAuth, req));
        assertEquals(HttpStatus.CONFLICT, dupReg.getStatus());
    }

    @Test
    void registerVehicleRejectsPayloadExceedingCategoryMax() {
        when(driverRepository.findByUserId(driverUserId)).thenReturn(Optional.of(driverProfile));
        when(categoryRepository.findByIdAndIsActiveTrue(categoryId)).thenReturn(Optional.of(activeCategory));

        VehicleRequest req = new VehicleRequest(
                categoryId, "KA-01-AB-9999", "Honda", "Activa", (short) 2022, new BigDecimal("40.00"), null
        );

        ApiException ex = assertThrows(ApiException.class, () -> vehicleService.registerVehicle(driverAuth, req));
        assertEquals("PAYLOAD_EXCEEDS_CATEGORY", ex.getErrorCode());
    }

    @Test
    void driverCannotAccessAnotherDriversVehicleButAdminCan() {
        UUID vehicleId = UUID.randomUUID();
        Vehicle otherVehicle = new Vehicle();
        otherVehicle.setId(vehicleId);
        otherVehicle.setDriverId(UUID.randomUUID());
        otherVehicle.setCategoryId(categoryId);
        otherVehicle.setRegistrationNumber("KA-05-XY-1111");
        otherVehicle.setPayloadCapacityKg(new BigDecimal("20.00"));

        when(vehicleRepository.findById(vehicleId)).thenReturn(Optional.of(otherVehicle));
        when(driverRepository.findByUserId(driverUserId)).thenReturn(Optional.of(driverProfile));

        assertThrows(ForbiddenException.class, () -> vehicleService.getVehicle(driverAuth, vehicleId));

        VehicleResponse adminView = vehicleService.getVehicle(adminAuth, vehicleId);
        assertEquals("KA-05-XY-1111", adminView.registrationNumber());

        when(vehicleRepository.findAll()).thenReturn(List.of(otherVehicle));
        assertEquals(1, vehicleService.listVehicles(adminAuth).size());
    }

    @Test
    void registerDocumentUsesPrivateBucketAndPendingStatus() {
        UUID vehicleId = UUID.randomUUID();
        Vehicle vehicle = new Vehicle();
        vehicle.setId(vehicleId);
        vehicle.setDriverId(driverId);

        when(vehicleRepository.findById(vehicleId)).thenReturn(Optional.of(vehicle));
        when(driverRepository.findByUserId(driverUserId)).thenReturn(Optional.of(driverProfile));
        when(documentRepository.save(any(VehicleDocument.class))).thenAnswer(inv -> {
            VehicleDocument doc = inv.getArgument(0);
            doc.setId(UUID.randomUUID());
            return doc;
        });

        CreateVehicleDocumentRequest req = new CreateVehicleDocumentRequest(
                VehicleDocumentType.RC, "rc.pdf", "application/pdf", 300_000L, LocalDate.now().plusYears(5)
        );

        VehicleDocumentResponse res = vehicleService.registerDocument(driverAuth, vehicleId, req);

        assertEquals("vehicle-documents", res.storageBucket());
        assertEquals(KycStatus.PENDING, res.verificationStatus());
        assertTrue(res.storagePath().startsWith("vehicles/" + vehicleId + "/RC/"));
        assertNull(res.signedUploadUrl());
    }

    @Test
    void getDocumentDownloadUrlEnforcesVehicleOwnershipAndStorageAvailability() {
        UUID vehicleId = UUID.randomUUID();
        UUID docId = UUID.randomUUID();
        Vehicle vehicle = new Vehicle();
        vehicle.setId(vehicleId);
        vehicle.setDriverId(driverId);

        VehicleDocument doc = new VehicleDocument();
        doc.setId(docId);
        doc.setVehicleId(vehicleId);
        doc.setStorageBucket("vehicle-documents");
        doc.setStoragePath("vehicles/" + vehicleId + "/RC/rc.pdf");

        when(vehicleRepository.findById(vehicleId)).thenReturn(Optional.of(vehicle));
        when(driverRepository.findByUserId(driverUserId)).thenReturn(Optional.of(driverProfile));
        when(documentRepository.findById(docId)).thenReturn(Optional.of(doc));

        // Storage unavailable -> 503 STORAGE_NOT_CONFIGURED
        ApiException notConfigured = assertThrows(ApiException.class,
                () -> vehicleService.getDocumentDownloadUrl(driverAuth, vehicleId, docId));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, notConfigured.getStatus());
        assertEquals("STORAGE_NOT_CONFIGURED", notConfigured.getErrorCode());

        // Document belonging to another vehicle -> 403 ForbiddenException
        UUID otherDocId = UUID.randomUUID();
        VehicleDocument otherVehicleDoc = new VehicleDocument();
        otherVehicleDoc.setId(otherDocId);
        otherVehicleDoc.setVehicleId(UUID.randomUUID());
        when(documentRepository.findById(otherDocId)).thenReturn(Optional.of(otherVehicleDoc));
        assertThrows(ForbiddenException.class,
                () -> vehicleService.getDocumentDownloadUrl(driverAuth, vehicleId, otherDocId));

        // Another driver's vehicle -> 403 ForbiddenException
        UUID otherVehicleId = UUID.randomUUID();
        Vehicle otherDriverVehicle = new Vehicle();
        otherDriverVehicle.setId(otherVehicleId);
        otherDriverVehicle.setDriverId(UUID.randomUUID());
        when(vehicleRepository.findById(otherVehicleId)).thenReturn(Optional.of(otherDriverVehicle));
        assertThrows(ForbiddenException.class,
                () -> vehicleService.getDocumentDownloadUrl(driverAuth, otherVehicleId, docId));

        // Configured storage -> signed URL generated for owner & SUPER_ADMIN
        SupabaseStorageService mockStorage = mock(SupabaseStorageService.class);
        when(mockStorage.isConfigured()).thenReturn(true);
        when(mockStorage.getSignedUrlTtlSeconds()).thenReturn(300);
        when(mockStorage.createSignedDownloadUrl("vehicle-documents", doc.getStoragePath()))
                .thenReturn("https://example.supabase.co/storage/v1/object/sign/vehicle-documents/token");

        VehicleService configuredService = new VehicleService(
                providerOf(vehicleRepository),
                providerOf(categoryRepository),
                providerOf(documentRepository),
                providerOf(driverRepository),
                mockStorage,
                new VehicleMapper()
        );

        SignedDownloadUrlResponse ownerRes = configuredService.getDocumentDownloadUrl(driverAuth, vehicleId, docId);
        assertTrue(ownerRes.signedUrl().contains("/object/sign/"));

        SignedDownloadUrlResponse adminRes = configuredService.getDocumentDownloadUrl(adminAuth, vehicleId, docId);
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
