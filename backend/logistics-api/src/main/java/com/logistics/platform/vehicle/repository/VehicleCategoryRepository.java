package com.logistics.platform.vehicle.repository;

import com.logistics.platform.vehicle.entity.VehicleCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleCategoryRepository extends JpaRepository<VehicleCategory, UUID> {

    List<VehicleCategory> findByIsActiveTrueOrderBySortOrderAsc();

    Optional<VehicleCategory> findByIdAndIsActiveTrue(UUID id);
}
