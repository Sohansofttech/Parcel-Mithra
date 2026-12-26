package com.logistics.platform.admin.dto;

import java.util.UUID;

/** Minimum customer fields needed by the loopback-only, read-only development preview. */
public record DevCustomerPreviewDto(
        UUID id,
        String fullName,
        String email,
        String role,
        String accountStatus,
        String city
) {
}
