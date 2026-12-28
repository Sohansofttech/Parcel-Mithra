package com.logistics.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.driver.dto.CreateDriverDocumentRequest;
import com.logistics.platform.driver.dto.DriverDocumentResponse;
import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.driver.dto.UpdateDriverProfileRequest;
import com.logistics.platform.driver.entity.DriverAvailability;
import com.logistics.platform.driver.entity.DriverDocumentType;
import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.driver.service.DriverService;
import com.logistics.platform.storage.SignedDownloadUrlResponse;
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
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
@Import(DriverControllerSecurityTest.TestJwtConfig.class)
class DriverControllerSecurityTest {

    private static final String TEST_ISSUER = "https://test-project.supabase.co/auth/v1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private KeyPair rsaKeyPair;

    @MockitoBean
    private DriverService driverService;

    @TestConfiguration
    static class TestJwtConfig {
        @Bean
        KeyPair driverTestRsaKeyPair() throws Exception {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        }

        @Bean
        JwtDecoder driverTestJwtDecoder(KeyPair driverTestRsaKeyPair) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder
                    .withPublicKey((RSAPublicKey) driverTestRsaKeyPair.getPublic())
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
    void driverMeRequiresAuthentication() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerRoleCannotAccessDriverEndpoints() throws Exception {
        String customerToken = signToken(UUID.randomUUID().toString(), "CUSTOMER");
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void driverAndSuperAdminCanFetchDriverProfile() throws Exception {
        UUID userId = UUID.randomUUID();
        DriverProfileResponse mockProfile = new DriverProfileResponse(
                UUID.randomUUID(), userId, "Mahesh Gowda", "mahesh@parcelmithra.in",
                "+919740054321", "ACTIVE", "KA03-20210045892", LocalDate.now().plusYears(3),
                KycStatus.APPROVED, DriverAvailability.OFFLINE, "Bengaluru",
                new BigDecimal("4.82"), 148, true, Instant.now(), Instant.now()
        );
        when(driverService.getMyProfile(any())).thenReturn(mockProfile);

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken(userId.toString(), "DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.licenseNumber").value("KA03-20210045892"));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken(UUID.randomUUID().toString(), "SUPER_ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void updateProfileRejectsPastLicenseExpiry() throws Exception {
        String driverToken = signToken(UUID.randomUUID().toString(), "DRIVER");
        UpdateDriverProfileRequest expired = new UpdateDriverProfileRequest(
                "KA03-20210045892", LocalDate.now().minusDays(1), "Bengaluru"
        );

        mockMvc.perform(put(ApiConstants.API_V1_PREFIX + "/drivers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(expired)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void registerDocumentValidatesMimeTypeAndFileSizeAndReturns201() throws Exception {
        String driverToken = signToken(UUID.randomUUID().toString(), "DRIVER");

        CreateDriverDocumentRequest invalidMime = new CreateDriverDocumentRequest(
                DriverDocumentType.PAN_CARD, "pan.exe", "application/x-msdownload", 1024L, null
        );
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/drivers/me/documents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidMime)))
                .andExpect(status().isBadRequest());

        CreateDriverDocumentRequest oversized = new CreateDriverDocumentRequest(
                DriverDocumentType.PAN_CARD, "pan.pdf", "application/pdf", 20_000_000L, null
        );
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/drivers/me/documents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(oversized)))
                .andExpect(status().isBadRequest());

        CreateDriverDocumentRequest valid = new CreateDriverDocumentRequest(
                DriverDocumentType.DRIVING_LICENSE_FRONT, "dl.pdf", "application/pdf", 245760L,
                LocalDate.now().plusYears(2)
        );
        DriverDocumentResponse created = new DriverDocumentResponse(
                UUID.randomUUID(), UUID.randomUUID(), DriverDocumentType.DRIVING_LICENSE_FRONT,
                "driver-documents", "drivers/d1/DRIVING_LICENSE_FRONT/dl.pdf", "application/pdf",
                245760L, LocalDate.now().plusYears(2), KycStatus.PENDING, null, null, null,
                Instant.now(), Instant.now()
        );
        when(driverService.registerDocument(any(), any())).thenReturn(created);

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/drivers/me/documents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"));
    }

    @Test
    void downloadDocumentRequiresAuthAndAllowsDriverOrAdmin() throws Exception {
        UUID docId = UUID.randomUUID();
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/me/documents/" + docId + "/download"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/me/documents/" + docId + "/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken(UUID.randomUUID().toString(), "CUSTOMER")))
                .andExpect(status().isForbidden());

        SignedDownloadUrlResponse signed = new SignedDownloadUrlResponse(
                docId, "driver-documents", "drivers/d1/PAN_CARD/pan.pdf",
                "https://example.supabase.co/storage/v1/object/sign/driver-documents/token", 300
        );
        when(driverService.getDocumentDownloadUrl(any(), any())).thenReturn(signed);

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/me/documents/" + docId + "/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken(UUID.randomUUID().toString(), "DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.storageBucket").value("driver-documents"))
                .andExpect(jsonPath("$.data.expiresInSeconds").value(300));
    }
}
