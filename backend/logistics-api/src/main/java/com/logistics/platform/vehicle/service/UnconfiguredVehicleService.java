package com.logistics.platform.vehicle.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.vehicle.dto.SaveVehicleRequest;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredVehicleService implements VehicleService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override
    public VehicleResponse getDriverVehicle(UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public VehicleResponse registerVehicle(UUID authenticatedUserId, SaveVehicleRequest request) {
        throw notConfigured();
    }

    @Override
    public VehicleResponse updateVehicle(UUID authenticatedUserId, UUID vehicleId, SaveVehicleRequest request) {
        throw notConfigured();
    }
}
