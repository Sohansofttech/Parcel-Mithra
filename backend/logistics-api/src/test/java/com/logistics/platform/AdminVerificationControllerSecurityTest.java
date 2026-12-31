package com.logistics.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.admin.dto.AdminReviewRequest;
import com.logistics.platform.admin.service.AdminVerificationService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.driver.dto.DriverDocumentResponse;
import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.driver.entity.DriverAvailability;
import com.logistics.platform.driver.entity.DriverDocumentType;
import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.vehicle.dto.VehicleDocumentResponse;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import com.logistics.platform.vehicle.entity.VehicleDocumentType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@TestPropertySource(properties = {
        "app.supabase.jwt.issuer=https://test-project.supabase.co/auth/v1",
        "app.supabase.jwt.jwks-uri=https://test-project.supabase.co/auth/v1/.well-known/jwks.json"
})
@Import(AdminVerificationControllerSecurityTest.TestJwtConfig.class)
class AdminVerificationControllerSecurityTest {

    private static final String TEST_ISSUER = "https://test-project.supabase.co/auth/v1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private KeyPair rsaKeyPair;

    @MockitoBean
    private AdminVerificationService adminVerificationService;

    @TestConfiguration
    static class TestJwtConfig {
        @Bean
        KeyPair adminTestRsaKeyPair() throws Exception {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        }

        @Bean
        JwtDecoder adminTestJwtDecoder(KeyPair adminTestRsaKeyPair) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder
                    .withPublicKey((RSAPublicKey) adminTestRsaKeyPair.getPublic())
                    .build();
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(TEST_ISSUER));
            return decoder;
        }
    }

    private String signToken(String subject, String role) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(subject)
                .issuer(TEST_ISSUER)
                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .claim("app_metadata", Map.of("role", role))
                .build();

        SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        signedJWT.sign(new RSASSASigner((RSAPrivateKey) rsaKeyPair.getPrivate()));
        return signedJWT.serialize();
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/drivers/pending"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/vehicles/pending"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void driverAndCustomerReceive403OnAllAdminVerificationEndpoints() throws Exception {
        String driverToken = signToken(UUID.randomUUID().toString(), "DRIVER");
        String customerToken = signToken(UUID.randomUUID().toString(), "CUSTOMER");
        UUID id = UUID.randomUUID();

        for (String token : List.of(driverToken, customerToken)) {
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/drivers/pending")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put(ApiConstants.API_V1_PREFIX + "/admin/drivers/" + id + "/kyc")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new AdminReviewRequest(KycStatus.APPROVED, null))))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/vehicles/pending")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put(ApiConstants.API_V1_PREFIX + "/admin/vehicles/" + id + "/compliance")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new AdminReviewRequest(KycStatus.APPROVED, null))))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void superAdminCanReviewDriversAndVehicles() throws Exception {
        String adminToken = signToken(UUID.randomUUID().toString(), "SUPER_ADMIN");
        UUID driverId = UUID.randomUUID();
        UUID docId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();

        when(adminVerificationService.reviewDriverKyc(any(), any(), any())).thenReturn(
                new DriverProfileResponse(driverId, UUID.randomUUID(), "Mahesh", "m@pm.in", "+919740054321",
                        "ACTIVE", "KA03-1234", LocalDate.now().plusYears(2), KycStatus.APPROVED,
                        DriverAvailability.OFFLINE, "Bengaluru", BigDecimal.ZERO, 0, true, Instant.now(), Instant.now())
        );
        mockMvc.perform(put(ApiConstants.API_V1_PREFIX + "/admin/drivers/" + driverId + "/kyc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminReviewRequest(KycStatus.APPROVED, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kycStatus").value("APPROVED"));

        when(adminVerificationService.reviewDriverDocument(any(), any(), any(), any())).thenReturn(
                new DriverDocumentResponse(docId, driverId, DriverDocumentType.DRIVING_LICENSE_FRONT,
                        "driver-documents", "drivers/d/dl.pdf", "application/pdf", 1024L, null,
                        KycStatus.APPROVED, null, Instant.now(), null, Instant.now(), Instant.now())
        );
        mockMvc.perform(put(ApiConstants.API_V1_PREFIX + "/admin/drivers/" + driverId + "/documents/" + docId + "/review")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminReviewRequest(KycStatus.APPROVED, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("APPROVED"));

        when(adminVerificationService.reviewVehicleCompliance(any(), any(), any())).thenReturn(
                new VehicleResponse(vehicleId, driverId, UUID.randomUUID(), "KA-01-AB-4821", "Honda", "Activa",
                        (short) 2023, new BigDecimal("25.00"), KycStatus.APPROVED, null, null, null, false, true, Instant.now(), Instant.now())
        );
        mockMvc.perform(put(ApiConstants.API_V1_PREFIX + "/admin/vehicles/" + vehicleId + "/compliance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminReviewRequest(KycStatus.APPROVED, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.complianceStatus").value("APPROVED"));

        when(adminVerificationService.reviewVehicleDocument(any(), any(), any(), any())).thenReturn(
                new VehicleDocumentResponse(docId, vehicleId, VehicleDocumentType.RC, "vehicle-documents",
                        "vehicles/v/rc.pdf", "application/pdf", 1024L, null, KycStatus.REJECTED,
                        "Expired RC", Instant.now(), null, Instant.now(), Instant.now())
        );
        mockMvc.perform(put(ApiConstants.API_V1_PREFIX + "/admin/vehicles/" + vehicleId + "/documents/" + docId + "/review")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminReviewRequest(KycStatus.REJECTED, "Expired RC"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("REJECTED"));
    }
}
