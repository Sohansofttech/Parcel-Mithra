package com.logistics.platform.config;

import java.time.Instant;
import java.util.List;

/**
 * Payload returned by {@code GET /api/v1/health}.
 */
public record HealthResponse(
        String service,
        String status,
        String version,
        String databaseStatus,
        String authStatus,
        List<String> activeProfiles,
        Instant timestamp
) {
}
