package com.logistics.platform.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.auth.service.OtpTokenService;
import com.logistics.platform.auth.service.PortalAccessPolicy;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.config.CorsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.sql.DataSource;
import java.io.IOException;
import java.util.Base64;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);
    private static final ObjectMapper JWT_JSON_MAPPER = new ObjectMapper();

    private final CorsProperties corsProperties;
    private final SupabaseJwtProperties jwtProperties;
    private final OtpTokenService otpTokenService;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final ObjectProvider<JwtDecoder> jwtDecoderProvider;
    private final Environment environment;
    private final ObjectProvider<DataSource> dataSourceProvider;
    private final PortalAccessPolicy portalAccessPolicy;

    public SecurityConfig(
            CorsProperties corsProperties,
            SupabaseJwtProperties jwtProperties,
            OtpTokenService otpTokenService,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            ObjectProvider<JwtDecoder> jwtDecoderProvider,
            Environment environment,
            ObjectProvider<DataSource> dataSourceProvider,
            PortalAccessPolicy portalAccessPolicy
    ) {
        this.corsProperties = corsProperties;
        this.jwtProperties = jwtProperties;
        this.otpTokenService = otpTokenService;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
        this.jwtDecoderProvider = jwtDecoderProvider;
        this.environment = environment;
        this.dataSourceProvider = dataSourceProvider;
        this.portalAccessPolicy = portalAccessPolicy;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        boolean allowDevDashboard = environment.acceptsProfiles(Profiles.of("dev-db"))
                && !environment.acceptsProfiles(Profiles.of("prod"))
                && environment.getProperty("parcelmithra.dev-preview.enabled", Boolean.class, false);

        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .authorizeHttpRequests(auth -> {
                    auth
                            .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                            .requestMatchers(HttpMethod.GET, ApiConstants.API_V1_PREFIX + "/health").permitAll()
                            .requestMatchers(HttpMethod.GET, ApiConstants.API_V1_PREFIX + "/auth/config").permitAll()
                            .requestMatchers(HttpMethod.POST,
                                    ApiConstants.API_V1_PREFIX + "/auth/otp/send",
                                    ApiConstants.API_V1_PREFIX + "/auth/otp/verify",
                                    ApiConstants.API_V1_PREFIX + "/auth/refresh",
                                    ApiConstants.API_V1_PREFIX + "/payments/webhook"
                            ).permitAll()
                            .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                            .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    if (allowDevDashboard) {
                        log.warn("Local dev-only read-only preview endpoints permitted under /dev/** (dev-db profile, explicit flag, loopback only). Path prefix: {}.",
                                ApiConstants.API_V1_PREFIX);
                        auth.requestMatchers(HttpMethod.GET, ApiConstants.API_V1_PREFIX + "/dev/**").permitAll();
                    }
                    auth
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/admin/**").hasRole("SUPER_ADMIN")
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/payments/admin/**").hasRole("SUPER_ADMIN")
                            .requestMatchers(HttpMethod.POST, ApiConstants.API_V1_PREFIX + "/driver/apply").authenticated()
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/driver/**").hasAnyRole("DRIVER", "SUPER_ADMIN")
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/drivers/**").hasAnyRole("DRIVER", "SUPER_ADMIN")
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/customers/**").hasAnyRole("CUSTOMER", "SUPER_ADMIN")
                            .requestMatchers(HttpMethod.GET, ApiConstants.API_V1_PREFIX + "/vehicles/categories").authenticated()
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/vehicles/**").hasAnyRole("DRIVER", "SUPER_ADMIN")
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/tracking/**").hasAnyRole("DRIVER", "SUPER_ADMIN")
                            .anyRequest().authenticated();
                });

        JwtDecoder compositeDecoder = buildCompositeJwtDecoder();
        if (compositeDecoder != null) {
            DataSource dataSource = dataSourceProvider.getIfAvailable();
            log.info("JWT resource server enabled (supabaseJwks={}, mobileOtpJwt={}, databaseRoleLookup={}).",
                    jwtProperties.isConfigured(), otpTokenService.isConfigured(), dataSource != null);
            SupabaseJwtAuthenticationConverter jwtConverter =
                    new SupabaseJwtAuthenticationConverter(dataSource, portalAccessPolicy);
            http.oauth2ResourceServer(oauth2 -> oauth2
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .jwt(jwt -> jwt
                            .decoder(compositeDecoder)
                            .jwtAuthenticationConverter(jwtConverter)
                    )
            );
        } else {
            log.warn("Neither SUPABASE_JWKS_URI nor APP_JWT_SECRET is configured. Protected endpoints remain locked (HTTP 401).");
        }

        return http.build();
    }

    JwtDecoder buildCompositeJwtDecoder() {
        // Spring Boot may provide a decoder from the configured Supabase issuer/JWKS.
        // Keep it as the Supabase branch; returning it directly would make OTP-issued
        // HS256 tokens fail even though they have their own strict decoder below.
        JwtDecoder injectedSupabaseDecoder = jwtDecoderProvider.getIfAvailable();
        JwtDecoder supabaseDecoder = injectedSupabaseDecoder != null
                ? injectedSupabaseDecoder
                : (jwtProperties.isConfigured() ? buildSupabaseJwtDecoder() : null);
        JwtDecoder otpDecoder = otpTokenService.isConfigured() ? otpTokenService.buildDecoder() : null;

        if (supabaseDecoder == null && otpDecoder == null) {
            return null;
        }
        if (supabaseDecoder != null && otpDecoder == null) {
            log.warn("APP_JWT_SECRET is not configured (min 32 bytes); mobile_otp HS256 tokens will be rejected with HTTP 401.");
            return supabaseDecoder;
        }
        if (supabaseDecoder == null) {
            return otpDecoder;
        }

        String otpIssuer = otpTokenService.getIssuer();
        return token -> {
            boolean useOtpDecoder = isIssuerMatch(token, otpIssuer);
            log.debug("Composite JWT decoder selected branch: {}", useOtpDecoder ? "mobile_otp_hs256" : "supabase_jwks_es256");
            if (useOtpDecoder) {
                return otpDecoder.decode(token);
            }
            return supabaseDecoder.decode(token);
        };
    }

    private static boolean isIssuerMatch(String token, String expectedIssuer) {
        if (token == null || expectedIssuer == null || expectedIssuer.isBlank()) {
            return false;
        }
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return false;
            }
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            JsonNode payload = JWT_JSON_MAPPER.readTree(decoded);
            return expectedIssuer.equals(payload.path("iss").asText(null));
        } catch (IllegalArgumentException | IOException ex) {
            // Routing is not validation. Delegate malformed input to the selected
            // strict decoder so Spring reports an ordinary invalid-token 401.
            return false;
        }
    }

    private JwtDecoder buildSupabaseJwtDecoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwtProperties.getJwksUri())
                .jwsAlgorithm(SignatureAlgorithm.ES256)
                .build();
        OAuth2TokenValidator<Jwt> validator = (jwtProperties.getIssuer() != null && !jwtProperties.getIssuer().isBlank())
                ? JwtValidators.createDefaultWithIssuer(jwtProperties.getIssuer())
                : new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault());
        decoder.setJwtValidator(validator);
        return decoder;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsProperties.getAllowedOriginList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", ApiConstants.CORRELATION_ID_HEADER));
        configuration.setExposedHeaders(List.of(ApiConstants.CORRELATION_ID_HEADER));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
