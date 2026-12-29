package com.logistics.platform.vehicle.service;

import com.logistics.platform.vehicle.dto.SaveVehicleRequest;
import com.logistics.platform.vehicle.dto.VehicleResponse;

import java.util.UUID;

/**
 * Driver two-wheeler vehicle registration, retrieval, and update service.
 */
public interface VehicleService {

    VehicleResponse getDriverVehicle(UUID authenticatedUserId);

    VehicleResponse registerVehicle(UUID authenticatedUserId, SaveVehicleRequest request);

    VehicleResponse updateVehicle(UUID authenticatedUserId, UUID vehicleId, SaveVehicleRequest request);
}
