package com.logistics.platform.auth.service;

import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/** Server-side decision for a requested Driver login; OTP alone never grants DRIVER. */
public final class DriverPortalLoginPolicy {

    private DriverPortalLoginPolicy() {
    }

    public static RoleName resolve(
            RoleName requestedRole,
            boolean driverRoleAssigned,
            boolean customerRoleAssigned,
            UUID driverProfileId,
            String driverKycStatus
    ) {
        if (requestedRole != RoleName.DRIVER) {
            return requestedRole;
        }
        if (driverRoleAssigned) {
            if (!"APPROVED".equals(driverKycStatus)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "DRIVER_NOT_APPROVED",
                        "Driver dashboard access requires approved KYC.");
            }
            return RoleName.DRIVER;
        }
        if (driverProfileId == null && customerRoleAssigned) {
            return RoleName.CUSTOMER;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "PORTAL_ACCESS_DENIED",
                "This account is not authorized for the selected portal.");
    }
}
