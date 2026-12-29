package com.logistics.platform.vehicle.service;

import com.logistics.platform.vehicle.dto.SaveVehicleRequest;
import com.logistics.platform.vehicle.dto.TwoWheelerVehicleResponse;

import java.util.UUID;

/**
 * Driver two-wheeler vehicle registration, retrieval, and update service.
 */
public interface TwoWheelerVehicleService {

    TwoWheelerVehicleResponse getDriverVehicle(UUID authenticatedUserId);

    TwoWheelerVehicleResponse registerVehicle(UUID authenticatedUserId, SaveVehicleRequest request);

    TwoWheelerVehicleResponse updateVehicle(UUID authenticatedUserId, UUID vehicleId, SaveVehicleRequest request);
}
