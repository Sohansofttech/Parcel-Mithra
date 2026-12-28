package com.logistics.platform.driver.entity;

/**
 * Matches PostgreSQL {@code driver_document_type} enum.
 */
public enum DriverDocumentType {
    DRIVING_LICENSE_FRONT,
    DRIVING_LICENSE_BACK,
    AADHAAR_MASKED,
    PAN_CARD,
    SELFIE_LIVE,
    POLICE_VERIFICATION,
    BANK_PROOF
}
