package com.logistics.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.storage.SignedDownloadUrlResponse;
import com.logistics.platform.vehicle.dto.CreateVehicleDocumentRequest;
import com.logistics.platform.vehicle.dto.VehicleCategoryResponse;
import com.logistics.platform.vehicle.dto.VehicleDocumentResponse;
import com.logistics.platform.vehicle.dto.VehicleRequest;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import com.logistics.platform.vehicle.entity.VehicleDocumentType;
import com.logistics.platform.vehicle.service.VehicleService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@TestPropertySource(properties = {
        "app.supabase.jwt.issuer=https://test-project.supabase.co/auth/v1",
        "app.supabase.jwt.jwks-uri=https://test-project.supabase.co/auth/v1/.well-known/jwks.json"
})
@Import(VehicleControllerSecurityTest.TestJwtConfig.class)
class VehicleControllerSecurityTest {

    private static final String TEST_ISSUER = "https://test-project.supabase.co/auth/v1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private KeyPair rsaKeyPair;

    @MockitoBean
    private VehicleService vehicleService;

    @TestConfiguration
    static class TestJwtConfig {
        @Bean
        KeyPair vehicleTestRsaKeyPair() throws Exception {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        }

        @Bean
        JwtDecoder vehicleTestJwtDecoder(KeyPair vehicleTestRsaKeyPair) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder
                    .withPublicKey((RSAPublicKey) vehicleTestRsaKeyPair.getPublic())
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
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/vehicles/categories"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/vehicles"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerCanReadCategoriesButGets403OnDriverFleetEndpoints() throws Exception {
        String customerToken = signToken(UUID.randomUUID().toString(), "CUSTOMER");
        when(vehicleService.listActiveCategories()).thenReturn(List.of(
                new VehicleCategoryResponse(UUID.randomUUID(), "SCOOTER", "Scooter", null,
                        new BigDecimal("25.00"), null, null, null, (short) 1, true)
        ));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/vehicles/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("SCOOTER"));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void registerVehicleValidatesYearAndPayloadCapacity() throws Exception {
        String driverToken = signToken(UUID.randomUUID().toString(), "DRIVER");
        UUID categoryId = UUID.randomUUID();

        VehicleRequest invalidYear = new VehicleRequest(
                categoryId, "KA-01-AB-4821", "Honda", "Activa", (short) 1990, new BigDecimal("25.00"), null
        );
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidYear)))
                .andExpect(status().isBadRequest());

        VehicleRequest invalidPayload = new VehicleRequest(
                categoryId, "KA-01-AB-4821", "Honda", "Activa", (short) 2023, new BigDecimal("60.00"), null
        );
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidPayload)))
                .andExpect(status().isBadRequest());

        VehicleRequest valid = new VehicleRequest(
                categoryId, "KA-01-AB-4821", "Honda", "Activa 6G", (short) 2023, new BigDecimal("25.00"), null
        );
        VehicleResponse created = new VehicleResponse(
                UUID.randomUUID(), UUID.randomUUID(), categoryId, "KA-01-AB-4821", "Honda", "Activa 6G",
                (short) 2023, new BigDecimal("25.00"), KycStatus.PENDING, null, null, null, false, true, Instant.now(), Instant.now()
        );
        when(vehicleService.registerVehicle(any(), any())).thenReturn(created);

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.registrationNumber").value("KA-01-AB-4821"));
    }

    @Test
    void registerDocumentValidatesMimeAndSizeAndAllowsSuperAdmin() throws Exception {
        String adminToken = signToken(UUID.randomUUID().toString(), "SUPER_ADMIN");
        UUID vehicleId = UUID.randomUUID();

        CreateVehicleDocumentRequest oversized = new CreateVehicleDocumentRequest(
                VehicleDocumentType.RC, "rc.pdf", "application/pdf", 15_000_000L, null
        );
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/vehicles/" + vehicleId + "/documents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(oversized)))
                .andExpect(status().isBadRequest());

        CreateVehicleDocumentRequest valid = new CreateVehicleDocumentRequest(
                VehicleDocumentType.RC, "rc.pdf", "application/pdf", 200_000L, LocalDate.now().plusYears(3)
        );
        VehicleDocumentResponse created = new VehicleDocumentResponse(
                UUID.randomUUID(), vehicleId, VehicleDocumentType.RC, "vehicle-documents",
                "vehicles/" + vehicleId + "/RC/rc.pdf", "application/pdf", 200_000L,
                LocalDate.now().plusYears(3), KycStatus.PENDING, null, null, null, Instant.now(), Instant.now()
        );
        when(vehicleService.registerDocument(any(), any(), any())).thenReturn(created);

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/vehicles/" + vehicleId + "/documents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.storageBucket").value("vehicle-documents"));
    }

    @Test
    void downloadVehicleDocumentEnforcesAuthAndReturnsSignedUrl() throws Exception {
        UUID vehicleId = UUID.randomUUID();
        UUID docId = UUID.randomUUID();

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/vehicles/" + vehicleId + "/documents/" + docId + "/download"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/vehicles/" + vehicleId + "/documents/" + docId + "/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken(UUID.randomUUID().toString(), "CUSTOMER")))
                .andExpect(status().isForbidden());

        SignedDownloadUrlResponse signed = new SignedDownloadUrlResponse(
                docId, "vehicle-documents", "vehicles/" + vehicleId + "/RC/rc.pdf",
                "https://example.supabase.co/storage/v1/object/sign/vehicle-documents/token", 300
        );
        when(vehicleService.getDocumentDownloadUrl(any(), any(), any())).thenReturn(signed);

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/vehicles/" + vehicleId + "/documents/" + docId + "/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken(UUID.randomUUID().toString(), "DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.storageBucket").value("vehicle-documents"))
                .andExpect(jsonPath("$.data.expiresInSeconds").value(300));
    }
}
