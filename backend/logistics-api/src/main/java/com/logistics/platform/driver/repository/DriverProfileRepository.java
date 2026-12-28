package com.logistics.platform.driver.repository;

import com.logistics.platform.driver.entity.DriverProfile;
import com.logistics.platform.driver.entity.KycStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DriverProfileRepository extends JpaRepository<DriverProfile, UUID> {

    Optional<DriverProfile> findByUserId(UUID userId);

    boolean existsByLicenseNumberAndUserIdNot(String licenseNumber, UUID userId);

    List<DriverProfile> findByKycStatusOrderByUpdatedAtAsc(KycStatus kycStatus);
}
