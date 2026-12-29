package com.logistics.platform.security;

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

import javax.sql.DataSource;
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

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    private final CorsProperties corsProperties;
    private final SupabaseJwtProperties jwtProperties;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final ObjectProvider<JwtDecoder> jwtDecoderProvider;
    private final Environment environment;
    private final ObjectProvider<DataSource> dataSourceProvider;

    public SecurityConfig(
            CorsProperties corsProperties,
            SupabaseJwtProperties jwtProperties,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            ObjectProvider<JwtDecoder> jwtDecoderProvider,
            Environment environment,
            ObjectProvider<DataSource> dataSourceProvider
    ) {
        this.corsProperties = corsProperties;
        this.jwtProperties = jwtProperties;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
        this.jwtDecoderProvider = jwtDecoderProvider;
        this.environment = environment;
        this.dataSourceProvider = dataSourceProvider;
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
                            .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                            .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    if (allowDevDashboard) {
                        log.warn("Local dev-only read-only preview endpoints permitted under /dev/** (dev-db profile, explicit flag, loopback only). Path prefix: {}.",
                                ApiConstants.API_V1_PREFIX);
                        auth.requestMatchers(HttpMethod.GET, ApiConstants.API_V1_PREFIX + "/dev/**").permitAll();
                    }
                    auth
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/admin/**").hasRole("SUPER_ADMIN")
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/driver/**").hasAnyRole("DRIVER", "SUPER_ADMIN")
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/drivers/**").hasAnyRole("DRIVER", "SUPER_ADMIN")
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/customers/**").hasAnyRole("CUSTOMER", "SUPER_ADMIN")
                            .requestMatchers(HttpMethod.GET, ApiConstants.API_V1_PREFIX + "/vehicles/categories").authenticated()
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/vehicles/**").hasAnyRole("DRIVER", "SUPER_ADMIN")
                            .requestMatchers(ApiConstants.API_V1_PREFIX + "/tracking/**").hasAnyRole("DRIVER", "SUPER_ADMIN")
                            .anyRequest().authenticated();
                });

        if (jwtProperties.isConfigured()) {
            DataSource dataSource = dataSourceProvider.getIfAvailable();
            if (dataSource != null) {
                log.info("Supabase JWT resource server enabled (issuerConfigured={}, jwksConfigured={}, databaseRoleLookup=true).",
                        jwtProperties.getIssuer() != null && !jwtProperties.getIssuer().isBlank(),
                        jwtProperties.getJwksUri() != null && !jwtProperties.getJwksUri().isBlank());
            } else {
                log.info("Supabase JWT resource server enabled (issuerConfigured={}, jwksConfigured={}, databaseRoleLookup=false).",
                        jwtProperties.getIssuer() != null && !jwtProperties.getIssuer().isBlank(),
                        jwtProperties.getJwksUri() != null && !jwtProperties.getJwksUri().isBlank());
            }
            JwtDecoder decoder = jwtDecoderProvider.getIfAvailable(this::buildJwtDecoder);
            SupabaseJwtAuthenticationConverter jwtConverter = new SupabaseJwtAuthenticationConverter(dataSource);
            http.oauth2ResourceServer(oauth2 -> oauth2
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .jwt(jwt -> jwt
                            .decoder(decoder)
                            .jwtAuthenticationConverter(jwtConverter)
                    )
            );
        } else {
            log.warn("SUPABASE_JWKS_URI is not configured. Protected endpoints remain locked (HTTP 401).");
        }

        return http.build();
    }

    private JwtDecoder buildJwtDecoder() {
        // Supabase's configured JWKS publishes an ES256 signing key. Nimbus's
        // JWK-set builder defaults to RS256, which rejects that valid key.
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
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", ApiConstants.CORRELATION_ID_HEADER));
        configuration.setExposedHeaders(List.of(ApiConstants.CORRELATION_ID_HEADER));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
