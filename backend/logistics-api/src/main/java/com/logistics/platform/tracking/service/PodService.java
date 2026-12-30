package com.logistics.platform.tracking.service;

import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;

import java.util.UUID;

/**
 * Canonical Proof of Delivery (POD) upload, verification, completion,
 * and driver earnings settlement service.
 */
public interface PodService {

    DocumentUploadUrlResponse createPodUploadUrl(
            UUID authenticatedUserId,
            UUID bookingId,
            PodUploadUrlRequest request
    );

    DriverTripHistoryItemDto submitProofOfDelivery(
            UUID authenticatedUserId,
            UUID bookingId,
            SubmitPodRequest request
    );
}
