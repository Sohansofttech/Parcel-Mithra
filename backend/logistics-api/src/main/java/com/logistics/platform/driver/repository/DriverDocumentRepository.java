package com.logistics.platform.driver.repository;

import com.logistics.platform.driver.entity.DriverDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DriverDocumentRepository extends JpaRepository<DriverDocument, UUID> {

    List<DriverDocument> findByDriverIdOrderByUpdatedAtDesc(UUID driverId);
}
