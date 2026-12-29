package com.logistics.platform.vehicle.repository;

import com.logistics.platform.vehicle.entity.VehicleDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VehicleDocumentRepository extends JpaRepository<VehicleDocument, UUID> {

    List<VehicleDocument> findByVehicleIdOrderByUpdatedAtDesc(UUID vehicleId);
}
