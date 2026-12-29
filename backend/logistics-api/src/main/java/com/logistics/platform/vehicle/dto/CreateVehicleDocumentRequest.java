package com.logistics.platform.vehicle.dto;

import com.logistics.platform.vehicle.entity.VehicleDocumentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

@Schema(description = "Request payload to register a vehicle compliance document in private storage.")
public record CreateVehicleDocumentRequest(
        @NotNull(message = "Document type is required.")
        @Schema(example = "RC")
        VehicleDocumentType documentType,

        @NotBlank(message = "File name is required.")
        @Size(max = 150, message = "File name must not exceed 150 characters.")
        @Schema(example = "rc_card.pdf")
        String fileName,

        @NotBlank(message = "MIME type is required.")
        @Pattern(
                regexp = "^(application/pdf|image/jpeg|image/png)$",
                message = "MIME type must be application/pdf, image/jpeg, or image/png."
        )
        @Schema(example = "application/pdf")
        String mimeType,

        @NotNull(message = "File size in bytes is required.")
        @Min(value = 1, message = "File size must be greater than 0 bytes.")
        @Max(value = 10485760, message = "File size must not exceed 10 MB (10485760 bytes).")
        @Schema(example = "312000")
        Long fileSizeBytes,

        @Future(message = "Document expiry date must be in the future.")
        @Schema(example = "2032-05-19")
        LocalDate expiryDate
) {
}
