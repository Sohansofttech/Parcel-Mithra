package com.logistics.platform.tracking.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Fallback {@link PodService} used when no PostgreSQL {@code DataSource} is configured.
 */
public class UnconfiguredPodService implements PodService {

    @Override
    public DocumentUploadUrlResponse createPodUploadUrl(
            UUID authenticatedUserId,
            UUID bookingId,
            PodUploadUrlRequest request
    ) {
        throw databaseNotConfigured();
    }

    @Override
    public DriverTripHistoryItemDto submitProofOfDelivery(
            UUID authenticatedUserId,
            UUID bookingId,
            SubmitPodRequest request
    ) {
        throw databaseNotConfigured();
    }

    private static ApiException databaseNotConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "PostgreSQL database is not configured in the active profile."
        );
    }
}
