package com.logistics.platform.config;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.security.SupabaseJwtProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/health")
@Tag(name = "Health", description = "Service liveness and configuration readiness checks")
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);

    private final Environment environment;
    private final ObjectProvider<DataSource> dataSourceProvider;
    private final SupabaseJwtProperties jwtProperties;
    private final String appName;
    private final String apiVersion;

    public HealthController(
            Environment environment,
            ObjectProvider<DataSource> dataSourceProvider,
            SupabaseJwtProperties jwtProperties,
            @Value("${app.name:Parcel Mithra}") String appName,
            @Value("${app.api-version:v1}") String apiVersion
    ) {
        this.environment = environment;
        this.dataSourceProvider = dataSourceProvider;
        this.jwtProperties = jwtProperties;
        this.appName = appName;
        this.apiVersion = apiVersion;
    }

    @GetMapping
    @Operation(summary = "Check API health", description = "Returns service status, active profiles, and honest integration readiness.")
    public ResponseEntity<ApiResponse<HealthResponse>> getHealth() {
        String dbStatus = checkDatabaseStatus();
        String authStatus = jwtProperties.isConfigured() ? "CONFIGURED" : "NOT_CONFIGURED";
        List<String> profiles = Arrays.asList(environment.getActiveProfiles());

        HealthResponse payload = new HealthResponse(
                appName + " Logistics API",
                "UP",
                apiVersion,
                dbStatus,
                authStatus,
                profiles,
                Instant.now()
        );

        return ResponseEntity.ok(ApiResponse.ok(
                payload,
                "Service is healthy",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    private String checkDatabaseStatus() {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource == null) {
            return "NOT_CONFIGURED";
        }
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(2) ? "CONNECTED" : "UNAVAILABLE";
        } catch (Exception ex) {
            log.warn("Database health check failed [{}]: {}", ex.getClass().getSimpleName(), ex.getMessage());
            return "UNAVAILABLE";
        }
    }
}
