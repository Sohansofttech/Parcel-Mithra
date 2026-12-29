package com.logistics.platform.driver.service;

import com.logistics.platform.driver.dto.ConfirmDocumentUploadRequest;
import com.logistics.platform.driver.dto.DocumentUploadUrlRequest;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverDocumentStatusDto;
import com.logistics.platform.driver.dto.DriverOnboardingResponse;
import com.logistics.platform.driver.dto.SubmitOnboardingRequest;

import java.util.UUID;

/**
 * Driver partner onboarding, compliance document signed-URL issuance, upload confirmation,
 * and KYC submission service.
 */
public interface DriverOnboardingService {

    DriverOnboardingResponse getOnboardingStatus(UUID authenticatedUserId);

    DocumentUploadUrlResponse createDocumentUploadUrl(UUID authenticatedUserId, DocumentUploadUrlRequest request);

    DriverDocumentStatusDto confirmDocumentUpload(UUID authenticatedUserId, ConfirmDocumentUploadRequest request);

    DriverOnboardingResponse submitOnboarding(UUID authenticatedUserId, SubmitOnboardingRequest request);
}
