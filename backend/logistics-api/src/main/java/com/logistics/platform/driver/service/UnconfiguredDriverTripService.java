package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import com.logistics.platform.driver.dto.TripTransitionRequest;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredDriverTripService implements DriverTripService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override
    public DriverActiveTripDto getActiveTrip(UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public DriverActiveTripDto transitionTrip(UUID authenticatedUserId, UUID tripId, TripTransitionRequest request) {
        throw notConfigured();
    }

    @Override
    public DocumentUploadUrlResponse createPodUploadUrl(UUID authenticatedUserId, UUID tripId, PodUploadUrlRequest request) {
        throw notConfigured();
    }

    @Override
    public DriverTripHistoryItemDto submitProofOfDelivery(UUID authenticatedUserId, UUID tripId, SubmitPodRequest request) {
        throw notConfigured();
    }

    @Override
    public List<DriverTripHistoryItemDto> getTripHistory(UUID authenticatedUserId, String statusFilter, String query) {
        throw notConfigured();
    }
}
