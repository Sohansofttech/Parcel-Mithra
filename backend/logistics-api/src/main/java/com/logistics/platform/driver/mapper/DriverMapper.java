package com.logistics.platform.driver.mapper;

import com.logistics.platform.auth.entity.Profile;
import com.logistics.platform.driver.dto.DriverDocumentResponse;
import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.driver.entity.DriverDocument;
import com.logistics.platform.driver.entity.DriverProfile;
import org.springframework.stereotype.Component;

@Component
public class DriverMapper {

    public DriverProfileResponse toProfileResponse(DriverProfile driver, Profile profile) {
        return new DriverProfileResponse(
                driver.getId(),
                driver.getUserId(),
                profile != null ? profile.getFullName() : null,
                profile != null ? profile.getEmail() : null,
                profile != null ? profile.getPhone() : null,
                profile != null ? profile.getAccountStatus() : null,
                driver.getLicenseNumber(),
                driver.getLicenseExpiryDate(),
                driver.getKycStatus(),
                driver.getAvailabilityStatus(),
                driver.getOperatingCity(),
                driver.getRatingAvg(),
                driver.getCompletedTripsCount(),
                driver.isActive(),
                driver.getCreatedAt(),
                driver.getUpdatedAt()
        );
    }

    public DriverDocumentResponse toDocumentResponse(DriverDocument doc, String signedUploadUrl) {
        return new DriverDocumentResponse(
                doc.getId(),
                doc.getDriverId(),
                doc.getDocumentType(),
                doc.getStorageBucket(),
                doc.getStoragePath(),
                doc.getMimeType(),
                doc.getFileSizeBytes(),
                doc.getExpiryDate(),
                doc.getVerificationStatus(),
                doc.getRejectionReason(),
                doc.getReviewedAt(),
                signedUploadUrl,
                doc.getCreatedAt(),
                doc.getUpdatedAt()
        );
    }
}
