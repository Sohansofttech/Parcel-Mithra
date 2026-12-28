package com.logistics.platform.vehicle.repository;

import com.logistics.platform.driver.entity.KycStatus;
import com.logistics.platform.vehicle.entity.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {

    List<Vehicle> findByDriverIdOrderByCreatedAtDesc(UUID driverId);

    List<Vehicle> findByComplianceStatusOrderByCreatedAtAsc(KycStatus complianceStatus);

    boolean existsByRegistrationNumber(String registrationNumber);

    boolean existsByRegistrationNumberAndIdNot(String registrationNumber, UUID id);
}
