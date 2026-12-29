package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.ConfirmDocumentUploadRequest;
import com.logistics.platform.driver.dto.DocumentUploadUrlRequest;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverDocumentStatusDto;
import com.logistics.platform.driver.dto.DriverOnboardingResponse;
import com.logistics.platform.driver.dto.SubmitOnboardingRequest;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredDriverOnboardingService implements DriverOnboardingService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override
    public DriverOnboardingResponse getOnboardingStatus(UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public DocumentUploadUrlResponse createDocumentUploadUrl(UUID authenticatedUserId, DocumentUploadUrlRequest request) {
        throw notConfigured();
    }

    @Override
    public DriverDocumentStatusDto confirmDocumentUpload(UUID authenticatedUserId, ConfirmDocumentUploadRequest request) {
        throw notConfigured();
    }

    @Override
    public DriverOnboardingResponse submitOnboarding(UUID authenticatedUserId, SubmitOnboardingRequest request) {
        throw notConfigured();
    }
}
