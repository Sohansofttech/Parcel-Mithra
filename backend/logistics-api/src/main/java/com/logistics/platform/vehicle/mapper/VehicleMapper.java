package com.logistics.platform.vehicle.mapper;

import com.logistics.platform.vehicle.dto.VehicleCategoryResponse;
import com.logistics.platform.vehicle.dto.VehicleDocumentResponse;
import com.logistics.platform.vehicle.dto.VehicleResponse;
import com.logistics.platform.vehicle.entity.Vehicle;
import com.logistics.platform.vehicle.entity.VehicleCategory;
import com.logistics.platform.vehicle.entity.VehicleDocument;
import org.springframework.stereotype.Component;

@Component
public class VehicleMapper {

    public VehicleCategoryResponse toCategoryResponse(VehicleCategory category) {
        return new VehicleCategoryResponse(
                category.getId(),
                category.getCode(),
                category.getDisplayName(),
                category.getDescription(),
                category.getMaxPayloadKg(),
                category.getCargoLengthFt(),
                category.getCargoWidthFt(),
                category.getCargoHeightFt(),
                category.getSortOrder(),
                category.isActive()
        );
    }

    public VehicleResponse toVehicleResponse(Vehicle vehicle) {
        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getDriverId(),
                vehicle.getCategoryId(),
                vehicle.getRegistrationNumber(),
                vehicle.getMake(),
                vehicle.getModel(),
                vehicle.getManufactureYear(),
                vehicle.getPayloadCapacityKg(),
                vehicle.getComplianceStatus(),
                vehicle.getComplianceReviewedAt(),
                vehicle.getComplianceReviewedBy(),
                vehicle.getComplianceRejectionReason(),
                vehicle.isAvailable(),
                vehicle.isActive(),
                vehicle.getCreatedAt(),
                vehicle.getUpdatedAt()
        );
    }

    public VehicleDocumentResponse toDocumentResponse(VehicleDocument doc, String signedUploadUrl) {
        return new VehicleDocumentResponse(
                doc.getId(),
                doc.getVehicleId(),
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
