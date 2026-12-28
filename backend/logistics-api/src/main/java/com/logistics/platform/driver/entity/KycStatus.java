package com.logistics.platform.driver.entity;

/**
 * Matches PostgreSQL {@code kyc_status} enum.
 */
public enum KycStatus {
    NOT_SUBMITTED,
    PENDING,
    APPROVED,
    REJECTED
}
