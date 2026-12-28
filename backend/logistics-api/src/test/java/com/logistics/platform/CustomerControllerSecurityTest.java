package com.logistics.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.customer.dto.CustomerAddressRequest;
import com.logistics.platform.customer.dto.CustomerAddressResponse;
import com.logistics.platform.customer.dto.CustomerProfileResponse;
import com.logistics.platform.customer.dto.UpdateCustomerProfileRequest;
import com.logistics.platform.customer.service.CustomerService;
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

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
@Import(CustomerControllerSecurityTest.TestJwtConfig.class)
class CustomerControllerSecurityTest {

    private static final String TEST_ISSUER = "https://test-project.supabase.co/auth/v1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private KeyPair rsaKeyPair;

    @MockitoBean
    private CustomerService customerService;

    @TestConfiguration
    static class TestJwtConfig {
        @Bean
        KeyPair customerTestRsaKeyPair() throws Exception {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        }

        @Bean
        JwtDecoder customerTestJwtDecoder(KeyPair customerTestRsaKeyPair) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder
                    .withPublicKey((RSAPublicKey) customerTestRsaKeyPair.getPublic())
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
    void customerMeRequiresAuthentication() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void driverRoleCannotAccessCustomerEndpoints() throws Exception {
        String driverToken = signToken(UUID.randomUUID().toString(), "DRIVER");
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCanFetchProfile() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = signToken(userId.toString(), "CUSTOMER");
        CustomerProfileResponse mockProfile = new CustomerProfileResponse(
                UUID.randomUUID(), userId, "Ananya Rao", "ananya@parcelmithra.in",
                "+919845012345", "ACTIVE", "BUSINESS", "Kaveri Traders", "29AABCK1234F1Z5",
                "Indiranagar", "Bengaluru", Instant.now(), Instant.now()
        );
        when(customerService.getMyProfile(any())).thenReturn(mockProfile);

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.fullName").value("Ananya Rao"))
                .andExpect(jsonPath("$.data.customerType").value("BUSINESS"));
    }

    @Test
    void updateProfileRejectsInvalidGstinAndInvalidCustomerType() throws Exception {
        String token = signToken(UUID.randomUUID().toString(), "CUSTOMER");
        UpdateCustomerProfileRequest badRequest = new UpdateCustomerProfileRequest(
                "ENTERPRISE", "Kaveri Traders", "INVALID-GST", "Indiranagar", "Bengaluru"
        );

        mockMvc.perform(put(ApiConstants.API_V1_PREFIX + "/customers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void createAddressRequiresValidCoordinatesAndPostalCode() throws Exception {
        String token = signToken(UUID.randomUUID().toString(), "CUSTOMER");

        CustomerAddressRequest missingCoords = new CustomerAddressRequest(
                "Warehouse", "100 Feet Road", null, "Bengaluru", "Karnataka",
                "560038", "Ananya", "+919845012345", null, null, null, true
        );
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(missingCoords)))
                .andExpect(status().isBadRequest());

        CustomerAddressRequest outOfBoundsCoords = new CustomerAddressRequest(
                "Warehouse", "100 Feet Road", null, "Bengaluru", "Karnataka",
                "560038", "Ananya", "+919845012345", 95.0, 200.0, null, true
        );
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(outOfBoundsCoords)))
                .andExpect(status().isBadRequest());

        CustomerAddressRequest validRequest = new CustomerAddressRequest(
                "Warehouse", "100 Feet Road", null, "Bengaluru", "Karnataka",
                "560038", "Ananya", "+919845012345", 12.978369, 77.640836, null, true
        );
        CustomerAddressResponse created = new CustomerAddressResponse(
                UUID.randomUUID(), UUID.randomUUID(), "Warehouse", "100 Feet Road", null,
                "Bengaluru", "Karnataka", "560038", "Ananya", "+919845012345",
                12.978369, 77.640836, null, true, Instant.now(), Instant.now()
        );
        when(customerService.createAddress(any(), any())).thenReturn(created);

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.postalCode").value("560038"))
                .andExpect(jsonPath("$.data.latitude").value(12.978369));
    }

    @Test
    void superAdminCanDeleteCustomerAddress() throws Exception {
        String adminToken = signToken(UUID.randomUUID().toString(), "SUPER_ADMIN");
        UUID addressId = UUID.randomUUID();

        mockMvc.perform(delete(ApiConstants.API_V1_PREFIX + "/customers/me/addresses/" + addressId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
