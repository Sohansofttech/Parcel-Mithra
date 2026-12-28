package com.logistics.platform.security;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.config.CorsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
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

    public SecurityConfig(
            CorsProperties corsProperties,
            SupabaseJwtProperties jwtProperties,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            ObjectProvider<JwtDecoder> jwtDecoderProvider
    ) {
        this.corsProperties = corsProperties;
        this.jwtProperties = jwtProperties;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
        this.jwtDecoderProvider = jwtDecoderProvider;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET, ApiConstants.API_V1_PREFIX + "/health").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers(ApiConstants.API_V1_PREFIX + "/admin/**").hasRole("SUPER_ADMIN")
                        .requestMatchers(ApiConstants.API_V1_PREFIX + "/drivers/**").hasAnyRole("DRIVER", "SUPER_ADMIN")
                        .requestMatchers(ApiConstants.API_V1_PREFIX + "/customers/**").hasAnyRole("CUSTOMER", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.GET, ApiConstants.API_V1_PREFIX + "/vehicles/categories").authenticated()
                        .requestMatchers(ApiConstants.API_V1_PREFIX + "/vehicles/**").hasAnyRole("DRIVER", "SUPER_ADMIN")
                        .anyRequest().authenticated()
                );

        if (jwtProperties.isConfigured()) {
            log.info("Supabase JWT resource server enabled using configured JWKS URI.");
            JwtDecoder decoder = jwtDecoderProvider.getIfAvailable(this::buildJwtDecoder);
            http.oauth2ResourceServer(oauth2 -> oauth2
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .jwt(jwt -> jwt
                            .decoder(decoder)
                            .jwtAuthenticationConverter(new SupabaseJwtAuthenticationConverter())
                    )
            );
        } else {
            log.warn("SUPABASE_JWT_JWKS_URI is not configured. Protected endpoints remain locked (HTTP 401).");
        }

        return http.build();
    }

    private JwtDecoder buildJwtDecoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwtProperties.getJwksUri()).build();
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
