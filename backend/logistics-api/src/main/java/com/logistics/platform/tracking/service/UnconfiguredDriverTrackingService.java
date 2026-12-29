package com.logistics.platform.tracking.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest.DriverLocationAckDto;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredDriverTrackingService implements DriverTrackingService {

    @Override
    public DriverLocationAckDto recordDriverLocation(UUID authenticatedUserId, DriverLocationUpdateRequest request) {
        throw new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }
}
