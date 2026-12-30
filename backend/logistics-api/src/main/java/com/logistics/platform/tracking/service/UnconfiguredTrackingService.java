package com.logistics.platform.tracking.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse;
import com.logistics.platform.tracking.dto.DriverActiveTripResponse;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.dto.TripTransitionRequest;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredTrackingService implements TrackingService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override
    public DriverActiveTripResponse getActiveTrip(UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public DriverActiveTripResponse transitionTrip(UUID bookingId, TripTransitionRequest request, UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public LocationAckResponse recordLocation(UUID bookingId, DriverLocationUpdateRequest request, UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public CustomerTrackingResponse getCustomerTracking(UUID bookingId, UUID authenticatedUserId, boolean isAdmin) {
        throw notConfigured();
    }
}
