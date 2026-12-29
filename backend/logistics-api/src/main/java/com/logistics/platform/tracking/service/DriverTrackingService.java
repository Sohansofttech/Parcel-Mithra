package com.logistics.platform.tracking.service;

import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest.DriverLocationAckDto;

import java.util.UUID;

/**
 * Driver active-trip GPS telemetry ingestion service.
 */
public interface DriverTrackingService {

    DriverLocationAckDto recordDriverLocation(UUID authenticatedUserId, DriverLocationUpdateRequest request);
}
