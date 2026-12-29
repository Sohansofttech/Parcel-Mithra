package com.logistics.platform.driver.service;

import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import com.logistics.platform.driver.dto.TripTransitionRequest;

import java.util.List;
import java.util.UUID;

/**
 * Driver active trip retrieval, workflow transition, Proof of Delivery, and trip history service.
 */
public interface DriverTripService {

    DriverActiveTripDto getActiveTrip(UUID authenticatedUserId);

    DriverActiveTripDto transitionTrip(UUID authenticatedUserId, UUID tripId, TripTransitionRequest request);

    DocumentUploadUrlResponse createPodUploadUrl(UUID authenticatedUserId, UUID tripId, PodUploadUrlRequest request);

    DriverTripHistoryItemDto submitProofOfDelivery(UUID authenticatedUserId, UUID tripId, SubmitPodRequest request);

    List<DriverTripHistoryItemDto> getTripHistory(UUID authenticatedUserId, String statusFilter, String query);
}
