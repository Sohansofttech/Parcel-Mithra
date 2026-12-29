package com.logistics.platform.driver.dto;

import com.logistics.platform.common.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Authoritative backend mapping from frontend onboarding document keys to private
 * Supabase Storage buckets and database document enums/tables.
 */
public enum DriverDocumentSpec {
    IDENTITY_PROOF(
            "identityProof",
            "Government ID Proof (Aadhaar / Voter ID)",
            true,
            "driver-documents",
            "AADHAAR_MASKED",
            true
    ),
    DRIVING_LICENSE(
            "drivingLicense",
            "Driving Licence (MCWG / MCWOG)",
            true,
            "driver-documents",
            "DRIVING_LICENSE_FRONT",
            true
    ),
    VEHICLE_RC(
            "vehicleRc",
            "Vehicle Registration Certificate (RC)",
            true,
            "vehicle-documents",
            "RC",
            false
    ),
    INSURANCE(
            "insurance",
            "Two-Wheeler Motor Insurance",
            true,
            "vehicle-documents",
            "INSURANCE",
            false
    ),
    SELFIE(
            "selfie",
            "Driver Live Selfie",
            true,
            "driver-documents",
            "SELFIE_LIVE",
            true
    ),
    PAN_CARD(
            "panCard",
            "PAN Card",
            false,
            "driver-documents",
            "PAN_CARD",
            true
    ),
    PUC_CERTIFICATE(
            "pucCertificate",
            "PUC / EV Exemption Certificate",
            false,
            "vehicle-documents",
            "PUC",
            false
    ),
    BANK_PROOF(
            "bankProof",
            "Bank Passbook / Cancelled Cheque",
            true,
            "driver-documents",
            "BANK_PROOF",
            true
    );

    public static final long MAX_SIZE_BYTES = 5L * 1024L * 1024L;
    public static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "application/pdf"
    );

    private static final Map<String, DriverDocumentSpec> BY_KEY = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(DriverDocumentSpec::key, Function.identity()));

    private final String key;
    private final String label;
    private final boolean required;
    private final String bucket;
    private final String dbDocumentType;
    private final boolean driverDocument;

    DriverDocumentSpec(
            String key,
            String label,
            boolean required,
            String bucket,
            String dbDocumentType,
            boolean driverDocument
    ) {
        this.key = key;
        this.label = label;
        this.required = required;
        this.bucket = bucket;
        this.dbDocumentType = dbDocumentType;
        this.driverDocument = driverDocument;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    public boolean required() {
        return required;
    }

    public String bucket() {
        return bucket;
    }

    public String dbDocumentType() {
        return dbDocumentType;
    }

    public boolean isDriverDocument() {
        return driverDocument;
    }

    public static DriverDocumentSpec requireByKey(String key) {
        if (key == null || key.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DOCUMENT_TYPE", "Document type is required.");
        }
        DriverDocumentSpec spec = BY_KEY.get(key.trim());
        if (spec == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DOCUMENT_TYPE",
                    "Unsupported documentType: " + key
            );
        }
        return spec;
    }

    public static String extensionForMimeType(String mimeType) {
        if (mimeType == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_MIME_TYPE", "MIME type is required.");
        }
        return switch (mimeType.trim().toLowerCase()) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "application/pdf" -> "pdf";
            default -> throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "UNSUPPORTED_MIME_TYPE",
                    "Only image/jpeg, image/png, and application/pdf files are supported."
            );
        };
    }
}
