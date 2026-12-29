package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverDocumentStatusDto;
import com.logistics.platform.driver.dto.DriverOnboardingResponse;
import com.logistics.platform.driver.service.DriverOnboardingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class DriverOnboardingControllerTest {

    private static final String DRIVERS_BASE = ApiConstants.API_V1_PREFIX + "/drivers";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DriverOnboardingService driverOnboardingService;

    @Test
    void unauthenticatedGetOnboardingReturns401() throws Exception {
        mockMvc.perform(get(DRIVERS_BASE + "/onboarding"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    void customerJwtGets403OnDriverOnboardingEndpoints() throws Exception {
        mockMvc.perform(get(DRIVERS_BASE + "/onboarding")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                .authorities(() -> "ROLE_CUSTOMER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    void uploadUrlRejectsUnsupportedMimeAndOversizedFile() throws Exception {
        UUID userId = UUID.randomUUID();

        mockMvc.perform(post(DRIVERS_BASE + "/documents/upload-url")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "documentType": "identityProof",
                                  "fileName": "id.gif",
                                  "mimeType": "image/gif",
                                  "sizeBytes": 1024
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));

        mockMvc.perform(post(DRIVERS_BASE + "/documents/upload-url")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "documentType": "identityProof",
                                  "fileName": "huge.pdf",
                                  "mimeType": "application/pdf",
                                  "sizeBytes": 6000000
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));
    }

    @Test
    void uploadUrlReturns503WhenStorageNotConfigured() throws Exception {
        UUID userId = UUID.randomUUID();
        when(driverOnboardingService.createDocumentUploadUrl(eq(userId), any()))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "STORAGE_NOT_CONFIGURED", "Storage not configured"));

        mockMvc.perform(post(DRIVERS_BASE + "/documents/upload-url")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "documentType": "identityProof",
                                  "fileName": "aadhaar.pdf",
                                  "mimeType": "application/pdf",
                                  "sizeBytes": 20480
                                }
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errors[0].code").value("STORAGE_NOT_CONFIGURED"));
    }

    @Test
    void uploadUrlAndConfirmReturnUserScopedPathAndPendingStatus() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID docId = UUID.randomUUID();
        String scopedPath = userId + "/identityProof-1234.pdf";

        when(driverOnboardingService.createDocumentUploadUrl(eq(userId), any()))
                .thenReturn(new DocumentUploadUrlResponse(
                        docId,
                        "identityProof",
                        "identityProof",
                        "driver-documents",
                        scopedPath,
                        "https://example.supabase.co/storage/v1/object/upload/sign/driver-documents/" + scopedPath + "?token=tok",
                        "tok",
                        300,
                        "identityProof-1234.pdf",
                        "application/pdf",
                        20480L,
                        "PENDING",
                        Instant.parse("2026-12-28T06:15:00Z"),
                        null
                ));

        mockMvc.perform(post(DRIVERS_BASE + "/documents/upload-url")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "documentType": "identityProof",
                                  "fileName": "aadhaar.pdf",
                                  "mimeType": "application/pdf",
                                  "sizeBytes": 20480
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.storagePath").value(scopedPath))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        when(driverOnboardingService.confirmDocumentUpload(eq(userId), any()))
                .thenReturn(new DriverDocumentStatusDto(
                        "identityProof",
                        "Government ID Proof (Aadhaar / Voter ID)",
                        true,
                        "PENDING",
                        "identityProof-1234.pdf",
                        "application/pdf",
                        20480L,
                        scopedPath,
                        Instant.parse("2026-12-28T06:15:30Z"),
                        null
                ));

        mockMvc.perform(post(DRIVERS_BASE + "/documents/confirm")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documentType\":\"identityProof\",\"storagePath\":\"" + scopedPath + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.storagePath").value(scopedPath));
    }

    @Test
    void submitOnboardingValidatesDeclarationAndAlwaysReturnsPendingKycStatus() throws Exception {
        UUID userId = UUID.randomUUID();
        String futureDate = LocalDate.now().plusYears(3).toString();

        mockMvc.perform(post(DRIVERS_BASE + "/onboarding")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "governmentIdType": "AADHAAR",
                                  "governmentIdMasked": "XXXX-XXXX-4912",
                                  "licenseNumber": "KA0320210045812",
                                  "licenseExpiryDate": "%s",
                                  "licenseClass": "MCWG",
                                  "bankAccountHolder": "Karthik Gowda",
                                  "bankName": "HDFC Bank",
                                  "bankAccountMasked": "XXXXXXXX7412",
                                  "bankIfscCode": "HDFC0001234",
                                  "bankUpiId": "karthik@okhdfcbank",
                                  "declarationAccepted": false
                                }
                                """.formatted(futureDate)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));

        when(driverOnboardingService.submitOnboarding(eq(userId), any()))
                .thenReturn(new DriverOnboardingResponse(
                        "PENDING",
                        null,
                        Instant.parse("2026-12-28T06:20:00Z"),
                        "AADHAAR",
                        "XXXX-XXXX-4912",
                        "KA0320210045812",
                        LocalDate.now().plusYears(3),
                        "MCWG",
                        "Karthik Gowda",
                        "HDFC Bank",
                        "XXXXXXXX7412",
                        "HDFC0001234",
                        "karthik@okhdfcbank",
                        Map.of()
                ));

        mockMvc.perform(post(DRIVERS_BASE + "/onboarding")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "governmentIdType": "AADHAAR",
                                  "governmentIdMasked": "XXXX-XXXX-4912",
                                  "licenseNumber": "KA0320210045812",
                                  "licenseExpiryDate": "%s",
                                  "licenseClass": "MCWG",
                                  "bankAccountHolder": "Karthik Gowda",
                                  "bankName": "HDFC Bank",
                                  "bankAccountMasked": "XXXXXXXX7412",
                                  "bankIfscCode": "HDFC0001234",
                                  "bankUpiId": "karthik@okhdfcbank",
                                  "declarationAccepted": true
                                }
                                """.formatted(futureDate)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.kycStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.licenseClass").value("MCWG"));
    }
}
