package com.logistics.platform.security;

import com.logistics.platform.auth.service.OtpTokenService;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.config.AppIntegrationProperties;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SecurityConfigJwtDecoderTest {

    private static final String TEST_SIGNING_SECRET = "security-test-signing-secret-at-least-32-bytes";

    @Test
    void injectedSupabaseDecoderDoesNotReplaceOtpDecoder() {
        JwtDecoder injectedSupabaseDecoder = mock(JwtDecoder.class);
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("supabaseJwtDecoder", injectedSupabaseDecoder);
        SecurityConfig config = config(beanFactory.getBeanProvider(JwtDecoder.class));

        OtpTokenService otpTokenService = otpTokenService();
        String otpAccessToken = otpTokenService.issueAccessToken(
                UUID.randomUUID(), "+919000000001", RoleName.SUPER_ADMIN, UUID.randomUUID()
        ).accessToken();

        Jwt decoded = config.buildCompositeJwtDecoder().decode(otpAccessToken);

        assertThat(decoded.getClaimAsString("user_role")).isEqualTo("SUPER_ADMIN");
        assertThat(decoded.getClaimAsMap("app_metadata")).containsEntry("provider", "mobile_otp");
        verifyNoInteractions(injectedSupabaseDecoder);
    }

    @Test
    void nonOtpIssuerContinuesThroughInjectedSupabaseDecoder() {
        JwtDecoder injectedSupabaseDecoder = mock(JwtDecoder.class);
        Jwt expected = Jwt.withTokenValue("accepted-by-supabase-decoder")
                .header("alg", "ES256")
                .issuer("https://issuer.example.test/auth/v1")
                .subject(UUID.randomUUID().toString())
                .build();
        String supabaseToken = jwtWithIssuer("https://issuer.example.test/auth/v1");
        when(injectedSupabaseDecoder.decode(supabaseToken)).thenReturn(expected);
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("supabaseJwtDecoder", injectedSupabaseDecoder);
        SecurityConfig config = config(beanFactory.getBeanProvider(JwtDecoder.class));

        assertThat(config.buildCompositeJwtDecoder().decode(supabaseToken)).isSameAs(expected);
        verify(injectedSupabaseDecoder).decode(supabaseToken);
    }

    @Test
    void otpDecoderRejectsExpiredWrongIssuerInvalidSignatureAndOpaqueRefreshTokens() throws Exception {
        OtpTokenService otpTokenService = otpTokenService();
        JwtDecoder decoder = otpTokenService.buildDecoder();
        Instant now = Instant.now();

        assertThatThrownBy(() -> decoder.decode(signedToken(
                "parcel-mithra-api", now.minusSeconds(600), now.minusSeconds(120)
        ))).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> decoder.decode(signedToken(
                "untrusted-issuer", now.minusSeconds(1), now.plusSeconds(300)
        ))).isInstanceOf(RuntimeException.class);

        String valid = otpTokenService.issueAccessToken(
                UUID.randomUUID(), "+919000000001", RoleName.SUPER_ADMIN, UUID.randomUUID()
        ).accessToken();
        String[] parts = valid.split("\\.");
        parts[2] = (parts[2].startsWith("A") ? "B" : "A") + parts[2].substring(1);
        assertThatThrownBy(() -> decoder.decode(String.join(".", parts)))
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> decoder.decode("opaque-refresh-token-value"))
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> decoder.decode(signedToken(
                "parcel-mithra-api", now.minusSeconds(1), null
        ))).isInstanceOf(RuntimeException.class);

        AppIntegrationProperties quoted = new AppIntegrationProperties();
        quoted.getAuth().setJwtSecret("\"" + TEST_SIGNING_SECRET + "\"");
        assertThat(quoted.getAuth().getJwtSecret()).isEqualTo(TEST_SIGNING_SECRET);
        quoted.getAuth().setJwtIssuer("'parcel-mithra-api'");
        assertThat(quoted.getAuth().getJwtIssuer()).isEqualTo("parcel-mithra-api");
    }

    private static SecurityConfig config(org.springframework.beans.factory.ObjectProvider<JwtDecoder> decoderProvider) {
        return new SecurityConfig(
                null,
                new SupabaseJwtProperties(),
                otpTokenService(),
                null,
                null,
                decoderProvider,
                null,
                null,
                null
        );
    }

    private static OtpTokenService otpTokenService() {
        AppIntegrationProperties properties = new AppIntegrationProperties();
        properties.getAuth().setJwtSecret(TEST_SIGNING_SECRET);
        properties.getAuth().setJwtIssuer("parcel-mithra-api");
        return new OtpTokenService(properties);
    }

    private static String jwtWithIssuer(String issuer) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String header = encoder.encodeToString("{\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
        String payload = encoder.encodeToString(("{\"iss\":\"" + issuer + "\"}").getBytes(StandardCharsets.UTF_8));
        String signature = encoder.encodeToString(new byte[]{1, 2, 3});
        return header + "." + payload + "." + signature;
    }

    private static String signedToken(String issuer, Instant issuedAt, Instant expiresAt) throws Exception {
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject(UUID.randomUUID().toString())
                .issueTime(Date.from(issuedAt));
        if (expiresAt != null) {
            builder.expirationTime(Date.from(expiresAt));
        }
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), builder.build());
        token.sign(new MACSigner(TEST_SIGNING_SECRET.getBytes(StandardCharsets.UTF_8)));
        return token.serialize();
    }
}
