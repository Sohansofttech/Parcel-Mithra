package com.logistics.platform;

import com.logistics.platform.admin.controller.AdminVerificationController;
import com.logistics.platform.admin.service.AdminVerificationService;
import com.logistics.platform.admin.service.AdminVerificationService.DocumentFilePayload;
import com.logistics.platform.auth.entity.Profile;
import com.logistics.platform.auth.repository.ProfileRepository;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.config.CorsProperties;
import com.logistics.platform.driver.entity.DriverDocument;
import com.logistics.platform.driver.entity.DriverDocumentType;
import com.logistics.platform.driver.entity.DriverProfile;
import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.driver.mapper.DriverMapper;
import com.logistics.platform.driver.repository.DriverDocumentRepository;
import com.logistics.platform.driver.repository.DriverProfileRepository;
import com.logistics.platform.driver.repository.DriverVerificationRepository;
import com.logistics.platform.security.RestAccessDeniedHandler;
import com.logistics.platform.security.RestAuthenticationEntryPoint;
import com.logistics.platform.security.SecurityConfig;
import com.logistics.platform.security.SupabaseJwtAuthenticationConverter;
import com.logistics.platform.security.SupabaseJwtProperties;
import com.logistics.platform.storage.SignedDownloadUrlResponse;
import com.logistics.platform.storage.SupabaseStorageService;
import com.logistics.platform.storage.SupabaseStorageService.StoredObjectData;
import com.logistics.platform.vehicle.entity.Vehicle;
import com.logistics.platform.vehicle.entity.VehicleDocument;
import com.logistics.platform.vehicle.entity.VehicleDocumentType;
import com.logistics.platform.vehicle.mapper.VehicleMapper;
import com.logistics.platform.vehicle.repository.VehicleDocumentRepository;
import com.logistics.platform.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminVerificationController.class)
@Import({
        SecurityConfig.class,
        CorsProperties.class,
        SupabaseJwtProperties.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@ActiveProfiles("dev")
class AdminDocumentPreviewTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private AdminVerificationService adminVerificationService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private com.logistics.platform.auth.service.OtpTokenService otpTokenService;
    @MockitoBean private com.logistics.platform.auth.service.PortalAccessPolicy portalAccessPolicy;

    @Test
    void nonAdminAndUnauthenticatedAreDeniedOnDocumentPreviewAndFileEndpoints() throws Exception {
        UUID driverId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        UUID docId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/admin/drivers/{d}/documents/{doc}/download", driverId, docId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/drivers/{d}/documents/{doc}/file", driverId, docId))
                .andExpect(status().isUnauthorized());

        for (String role : new String[]{"ROLE_CUSTOMER", "ROLE_DRIVER"}) {
            mockMvc.perform(get("/api/v1/admin/drivers/{d}/documents/{doc}/download", driverId, docId)
                            .with(jwt().authorities(new SimpleGrantedAuthority(role))))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/admin/drivers/{d}/documents/{doc}/file", driverId, docId)
                            .with(jwt().authorities(new SimpleGrantedAuthority(role))))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/admin/vehicles/{v}/documents/{doc}/download", vehicleId, docId)
                            .with(jwt().authorities(new SimpleGrantedAuthority(role))))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/admin/vehicles/{v}/documents/{doc}/file", vehicleId, docId)
                            .with(jwt().authorities(new SimpleGrantedAuthority(role))))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void adminCanRetrieveSignedPreviewUrlDownloadPdfAndPreviewImage() throws Exception {
        UUID driverId = UUID.randomUUID();
        UUID docId = UUID.randomUUID();
        Instant now = Instant.now();

        when(adminVerificationService.createDriverDocumentPreview(any(), eq(driverId), eq(docId)))
                .thenReturn(new SignedDownloadUrlResponse(
                        docId, "driver-documents", "drivers/d/dl.pdf",
                        "https://example.supabase.co/storage/v1/object/sign/driver-documents/dl.pdf?token=abc",
                        300, "dl.pdf", "application/pdf", 2048L,
                        "DRIVING_LICENSE_FRONT", "Ramesh Kumar", "PENDING", now, now.plusSeconds(300)
                ));

        mockMvc.perform(get("/api/v1/admin/drivers/{d}/documents/{doc}/download", driverId, docId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.signedUrl").isNotEmpty())
                .andExpect(jsonPath("$.data.fileName").value("dl.pdf"))
                .andExpect(jsonPath("$.data.mimeType").value("application/pdf"))
                .andExpect(jsonPath("$.data.ownerName").value("Ramesh Kumar"));

        byte[] pdfBytes = "%PDF-1.4 sample".getBytes();
        when(adminVerificationService.downloadDriverDocumentFile(any(), eq(driverId), eq(docId)))
                .thenReturn(new DocumentFilePayload(pdfBytes, "application/pdf", "dl.pdf"));

        mockMvc.perform(get("/api/v1/admin/drivers/{d}/documents/{doc}/file", driverId, docId)
                        .param("download", "true")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("dl.pdf")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(pdfBytes));

        UUID vehicleId = UUID.randomUUID();
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        when(adminVerificationService.downloadVehicleDocumentFile(any(), eq(vehicleId), eq(docId)))
                .thenReturn(new DocumentFilePayload(pngBytes, "image/png", "rc.png"));

        mockMvc.perform(get("/api/v1/admin/vehicles/{v}/documents/{doc}/file", vehicleId, docId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("inline")))
                .andExpect(content().bytes(pngBytes));
    }

    @Test
    void serviceValidatesDriverOwnershipAndMissingStorageObject() {
        DriverProfileRepository driverRepo = mock(DriverProfileRepository.class);
        DriverDocumentRepository driverDocRepo = mock(DriverDocumentRepository.class);
        DriverVerificationRepository verificationRepo = mock(DriverVerificationRepository.class);
        VehicleRepository vehicleRepo = mock(VehicleRepository.class);
        VehicleDocumentRepository vehicleDocRepo = mock(VehicleDocumentRepository.class);
        ProfileRepository profileRepo = mock(ProfileRepository.class);
        SupabaseStorageService storage = mock(SupabaseStorageService.class);

        AdminVerificationService svc = new AdminVerificationService(
                providerOf(driverRepo), providerOf(driverDocRepo), providerOf(verificationRepo),
                providerOf(vehicleRepo), providerOf(vehicleDocRepo), providerOf(profileRepo),
                providerOf(storage), new DriverMapper(), new VehicleMapper()
        );

        UUID adminId = UUID.randomUUID();
        Authentication adminAuth = new SupabaseJwtAuthenticationConverter().convert(
                Jwt.withTokenValue("t").header("alg", "RS256").subject(adminId.toString())
                        .claim("app_metadata", Map.of("role", RoleName.SUPER_ADMIN.name())).build()
        );

        UUID driverA = UUID.randomUUID();
        UUID driverB = UUID.randomUUID();
        UUID docId = UUID.randomUUID();
        UUID userA = UUID.randomUUID();

        DriverProfile dpA = new DriverProfile(userA);
        dpA.setId(driverA);
        DriverProfile dpB = new DriverProfile(UUID.randomUUID());
        dpB.setId(driverB);
        Profile profileA = mock(Profile.class);
        when(profileA.getFullName()).thenReturn("Ramesh");

        DriverDocument doc = new DriverDocument();
        doc.setId(docId);
        doc.setDriverId(driverA);
        doc.setDocumentType(DriverDocumentType.DRIVING_LICENSE_FRONT);
        doc.setStorageBucket("driver-documents");
        doc.setStoragePath("userA/dl.pdf");
        doc.setMimeType("application/pdf");
        doc.setFileSizeBytes(1200L);
        doc.setVerificationStatus(KycStatus.PENDING);

        when(driverRepo.findById(driverA)).thenReturn(Optional.of(dpA));
        when(driverRepo.findById(driverB)).thenReturn(Optional.of(dpB));
        when(driverDocRepo.findById(docId)).thenReturn(Optional.of(doc));
        when(profileRepo.findById(userA)).thenReturn(Optional.of(profileA));
        when(storage.isConfigured()).thenReturn(true);
        when(storage.getSignedUrlTtlSeconds()).thenReturn(300);

        // Wrong driver/document combination -> 404
        assertThrows(ResourceNotFoundException.class,
                () -> svc.createDriverDocumentPreview(adminAuth, driverB, docId));

        // Missing storage object -> 404 STORAGE_OBJECT_NOT_FOUND
        when(storage.createSignedDownloadUrl("driver-documents", "userA/dl.pdf"))
                .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "STORAGE_OBJECT_NOT_FOUND", "Not found"));
        ApiException missingEx = assertThrows(ApiException.class,
                () -> svc.createDriverDocumentPreview(adminAuth, driverA, docId));
        assertEquals(HttpStatus.NOT_FOUND, missingEx.getStatus());
        assertEquals("STORAGE_OBJECT_NOT_FOUND", missingEx.getErrorCode());

        // Valid vehicle download
        UUID vehicleId = UUID.randomUUID();
        UUID vDocId = UUID.randomUUID();
        Vehicle vehicle = new Vehicle();
        vehicle.setId(vehicleId);
        vehicle.setDriverId(driverA);
        VehicleDocument vDoc = new VehicleDocument();
        vDoc.setId(vDocId);
        vDoc.setVehicleId(vehicleId);
        vDoc.setDocumentType(VehicleDocumentType.RC);
        vDoc.setStorageBucket("vehicle-documents");
        vDoc.setStoragePath("userA/rc.jpg");
        vDoc.setMimeType("image/jpeg");
        when(vehicleRepo.findById(vehicleId)).thenReturn(Optional.of(vehicle));
        when(vehicleDocRepo.findById(vDocId)).thenReturn(Optional.of(vDoc));
        when(storage.downloadObject("vehicle-documents", "userA/rc.jpg"))
                .thenReturn(new StoredObjectData(new byte[]{1, 2, 3}, "image/jpeg"));

        DocumentFilePayload payload = svc.downloadVehicleDocumentFile(adminAuth, vehicleId, vDocId);
        assertEquals("image/jpeg", payload.contentType());
        assertEquals("rc.jpg", payload.fileName());
        assertEquals(3, payload.bytes().length);
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> providerOf(T instance) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        lenient().when(provider.getIfAvailable()).thenReturn(instance);
        lenient().when(provider.getIfAvailable(any())).thenReturn(instance);
        return provider;
    }
}
