package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.security.SecurityUtils;
import com.logistics.platform.security.SupabaseJwtAuthenticationConverter;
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
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@TestPropertySource(properties = {
        "app.supabase.jwt.issuer=https://test-project.supabase.co/auth/v1",
        "app.supabase.jwt.jwks-uri=https://test-project.supabase.co/auth/v1/.well-known/jwks.json"
})
@Import(SecurityAuthorizationTest.TestJwtConfig.class)
class SecurityAuthorizationTest {

    private static final String TEST_ISSUER = "https://test-project.supabase.co/auth/v1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private KeyPair rsaKeyPair;

    @TestConfiguration
    static class TestJwtConfig {

        @Bean
        KeyPair testRsaKeyPair() throws Exception {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        }

        @Bean
        JwtDecoder jwtDecoder(KeyPair testRsaKeyPair) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder
                    .withPublicKey((RSAPublicKey) testRsaKeyPair.getPublic())
                    .build();
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(TEST_ISSUER));
            return decoder;
        }

        @RestController
        static class TestSecuredController {
            @GetMapping(ApiConstants.API_V1_PREFIX + "/customers/test-probe")
            public Map<String, String> customerProbe(Authentication auth) {
                return Map.of("userId", SecurityUtils.getCurrentUserId(auth));
            }

            @GetMapping(ApiConstants.API_V1_PREFIX + "/drivers/test-probe")
            public Map<String, String> driverProbe(Authentication auth) {
                return Map.of("userId", SecurityUtils.getCurrentUserId(auth));
            }

            @GetMapping(ApiConstants.API_V1_PREFIX + "/admin/test-probe")
            public Map<String, String> adminProbe(Authentication auth) {
                return Map.of("userId", SecurityUtils.getCurrentUserId(auth));
            }
        }
    }

    private String signToken(String subject, String issuer, Instant expiresAt, Map<String, Object> extraClaims)
            throws Exception {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .subject(subject)
                .issuer(issuer)
                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                .expirationTime(Date.from(expiresAt));
        extraClaims.forEach(claims::claim);

        SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims.build());
        signedJWT.sign(new RSASSASigner((RSAPrivateKey) rsaKeyPair.getPrivate()));
        return signedJWT.serialize();
    }

    @Test
    void missingJwtIsRejectedWith401() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/test-probe"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    void invalidJwtIsRejectedWith401() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    void expiredJwtIsRejectedWith401() throws Exception {
        String expiredToken = signToken(
                "user-123",
                TEST_ISSUER,
                Instant.now().minusSeconds(300),
                Map.of("app_metadata", Map.of("role", "CUSTOMER"))
        );

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongIssuerJwtIsRejectedWith401() throws Exception {
        String wrongIssuerToken = signToken(
                "user-123",
                "https://evil-issuer.example.com",
                Instant.now().plusSeconds(300),
                Map.of("app_metadata", Map.of("role", "CUSTOMER"))
        );

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + wrongIssuerToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerRoleCanAccessCustomerEndpointOnly() throws Exception {
        String token = signToken(
                "cust-uuid-1",
                TEST_ISSUER,
                Instant.now().plusSeconds(300),
                Map.of("app_metadata", Map.of("role", "CUSTOMER"))
        );

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("cust-uuid-1"));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void driverRoleCanAccessDriverEndpointOnly() throws Exception {
        String token = signToken(
                "drv-uuid-1",
                TEST_ISSUER,
                Instant.now().plusSeconds(300),
                Map.of("app_metadata", Map.of("role", "DRIVER"))
        );

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("drv-uuid-1"));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void superAdminRoleCanAccessAllRoleEndpoints() throws Exception {
        String token = signToken(
                "admin-uuid-1",
                TEST_ISSUER,
                Instant.now().plusSeconds(300),
                Map.of("app_metadata", Map.of("role", "SUPER_ADMIN"))
        );

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void untrustedUserMetadataRoleIsIgnored() throws Exception {
        String token = signToken(
                "cust-uuid-2",
                TEST_ISSUER,
                Instant.now().plusSeconds(300),
                Map.of("user_metadata", Map.of("role", "SUPER_ADMIN"))
        );

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/test-probe")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownershipCheckAllowsOwnerAndAdminButBlocksOtherUsers() {
        SupabaseJwtAuthenticationConverter converter = new SupabaseJwtAuthenticationConverter();
        Jwt customerJwt = Jwt.withTokenValue("t")
                .header("alg", "RS256")
                .subject("owner-1")
                .claim("app_metadata", Map.of("role", RoleName.CUSTOMER.name()))
                .build();
        Authentication customerAuth = converter.convert(customerJwt);

        SecurityUtils.assertOwnerOrAdmin(customerAuth, "owner-1");
        assertThrows(ForbiddenException.class, () -> SecurityUtils.assertOwnerOrAdmin(customerAuth, "other-2"));
        assertEquals("owner-1", SecurityUtils.getCurrentUserId(customerAuth));
    }
}
