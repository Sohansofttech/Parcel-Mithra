package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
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
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@TestPropertySource(properties = {
        "app.supabase.jwt.issuer=https://test-project.supabase.co/auth/v1",
        "app.supabase.jwt.jwks-uri=https://test-project.supabase.co/auth/v1/.well-known/jwks.json"
})
@Import(AuthControllerSecurityTest.TestJwtConfig.class)
class AuthControllerSecurityTest {

    private static final String TEST_ISSUER = "https://test-project.supabase.co/auth/v1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private KeyPair rsaKeyPair;

    @TestConfiguration
    static class TestJwtConfig {
        @Bean
        KeyPair authTestRsaKeyPair() throws Exception {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        }

        @Bean
        JwtDecoder authTestJwtDecoder(KeyPair authTestRsaKeyPair) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder
                    .withPublicKey((RSAPublicKey) authTestRsaKeyPair.getPublic())
                    .build();
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(TEST_ISSUER));
            return decoder;
        }
    }

    @Test
    void authMeRequiresAuthenticationAndReturnsResolvedJwtRole() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/auth/me"))
                .andExpect(status().isUnauthorized());

        String userId = UUID.randomUUID().toString();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(userId)
                .issuer(TEST_ISSUER)
                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .claim("email", "driver@parcelmithra.in")
                .claim("app_metadata", Map.of("role", "DRIVER"))
                .build();

        SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        signedJWT.sign(new RSASSASigner((RSAPrivateKey) rsaKeyPair.getPrivate()));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signedJWT.serialize()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(userId))
                .andExpect(jsonPath("$.data.email").value("driver@parcelmithra.in"))
                .andExpect(jsonPath("$.data.primaryRole").value("DRIVER"));
    }

    @Test
    void otpSendAndVerifyArePublicRoutesAndReachRequestValidationWithoutBearerToken() throws Exception {
        // Invalid DTOs are deliberate: validation runs before the OTP service, so
        // this proves the security chain permits unauthenticated access without
        // sending an SMS or invoking reCAPTCHA/Fast2SMS integrations.
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/auth/otp/send")
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/auth/otp/verify")
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }
}
