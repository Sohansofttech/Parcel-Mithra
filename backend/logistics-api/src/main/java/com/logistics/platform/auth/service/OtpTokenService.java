package com.logistics.platform.auth.service;

import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

/**
 * Mints and validates short-lived HS256 access JWTs issued after verified Mobile OTP login.
 * Never embeds secrets or mutable user_metadata. Role claims remain authoritative via DB lookup.
 */
@Service
public class OtpTokenService {

    private final AppIntegrationProperties properties;

    public OtpTokenService(AppIntegrationProperties properties) {
        this.properties = properties;
    }

    public boolean isConfigured() {
        return properties.getAuth().isJwtSecretConfigured();
    }

    public String getIssuer() {
        return properties.getAuth().getJwtIssuer();
    }

    public record IssuedToken(String accessToken, Instant expiresAt, long expiresInSeconds) {
    }

    public IssuedToken issueAccessToken(UUID userId, String phoneE164, RoleName role, UUID sessionId) {
        if (!isConfigured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "JWT_NOT_CONFIGURED",
                    "Session signing secret (APP_JWT_SECRET, min 32 bytes) is not configured on the server."
            );
        }
        Instant now = Instant.now();
        long ttl = Math.max(300L, properties.getAuth().getAccessTokenTtlSeconds());
        Instant exp = now.plusSeconds(ttl);

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(getIssuer())
                .subject(userId.toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(exp))
                .claim("phone", phoneE164)
                .claim("sid", sessionId.toString())
                .claim("token_use", "access")
                .claim("user_role", role.name())
                .claim("app_metadata", Map.of("role", role.name(), "provider", "mobile_otp"))
                .build();

        try {
            SecretKey key = secretKey();
            JWSSigner signer = new MACSigner(key);
            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.HS256)
                    .type(JOSEObjectType.JWT)
                    .build();
            SignedJWT signedJWT = new SignedJWT(header, claims);
            signedJWT.sign(signer);
            return new IssuedToken(signedJWT.serialize(), exp, ttl);
        } catch (JOSEException ex) {
            throw new IllegalStateException("Unable to sign access token", ex);
        }
    }

    public JwtDecoder buildDecoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey())
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        OAuth2TokenValidator<Jwt> requiredClaimsValidator = jwt -> {
            if (jwt.getExpiresAt() == null) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Access token is missing expiration (exp).", null));
            }
            if (jwt.getIssuedAt() == null) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Access token is missing issued-at (iat).", null));
            }
            String subject = jwt.getSubject();
            if (subject == null || subject.isBlank()) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Access token is missing subject (sub).", null));
            }
            try {
                UUID.fromString(subject);
            } catch (IllegalArgumentException ex) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Access token subject must be a valid UUID.", null));
            }
            Object tokenUse = jwt.getClaims().get("token_use");
            if (tokenUse != null && !"access".equals(tokenUse)) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Only access tokens may be used as Bearer credentials.", null));
            }
            Object typHeader = jwt.getHeaders().get("typ");
            if (typHeader instanceof String typ && typ.toLowerCase(java.util.Locale.ROOT).contains("refresh")) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Refresh tokens cannot be used as Bearer access tokens.", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(getIssuer()),
                requiredClaimsValidator
        );
        decoder.setJwtValidator(validator);
        return decoder;
    }

    private SecretKey secretKey() {
        byte[] bytes = properties.getAuth().getJwtSecret().getBytes(StandardCharsets.UTF_8);
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}
