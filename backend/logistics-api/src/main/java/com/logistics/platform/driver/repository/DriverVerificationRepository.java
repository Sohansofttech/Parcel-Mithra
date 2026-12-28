package com.logistics.platform.driver.repository;

import com.logistics.platform.driver.entity.DriverVerification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DriverVerificationRepository extends JpaRepository<DriverVerification, UUID> {

    List<DriverVerification> findByDriverIdOrderByReviewedAtDesc(UUID driverId);
}
