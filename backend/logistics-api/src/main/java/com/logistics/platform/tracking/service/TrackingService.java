package com.logistics.platform.tracking.service;

import com.logistics.platform.tracking.dto.CustomerTrackingResponse;
import com.logistics.platform.tracking.dto.DriverActiveTripResponse;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.dto.TripTransitionRequest;

import java.util.UUID;

/**
 * Service for driver trip lifecycle transitions, GPS telemetry ingestion,
 * and customer live-tracking views.
 */
public interface TrackingService {

    DriverActiveTripResponse getActiveTrip(UUID authenticatedUserId);

    DriverActiveTripResponse transitionTrip(UUID bookingId, TripTransitionRequest request, UUID authenticatedUserId);

    LocationAckResponse recordLocation(UUID bookingId, DriverLocationUpdateRequest request, UUID authenticatedUserId);

    CustomerTrackingResponse getCustomerTracking(UUID bookingId, UUID authenticatedUserId, boolean isAdmin);
}
