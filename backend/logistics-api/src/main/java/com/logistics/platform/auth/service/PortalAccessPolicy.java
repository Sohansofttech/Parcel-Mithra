package com.logistics.platform.auth.service;

import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Locale;

/** Resolves requested portal names and gates the single-number dev/test multi-portal allowance. */
@Service
public class PortalAccessPolicy {

    private final AppIntegrationProperties properties;
    private final Environment environment;

    public PortalAccessPolicy(AppIntegrationProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    public RoleName parseRequestedPortal(String portal) {
        if (portal == null || portal.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PORTAL_REQUIRED", "Select a portal before verifying OTP.");
        }
        String normalized = portal.trim().toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "_")
                .replaceAll("^_|_$", "");
        if (normalized.equals("AGENT") || normalized.equals("PARTNER") || normalized.equals("AGENT_PARTNER")) {
            normalized = RoleName.DRIVER.name();
        }
        try {
            return RoleName.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PORTAL_INVALID", "The selected portal is not supported.");
        }
    }

    public boolean isDevTestSharedPortalPhone(String normalizedPhone) {
        AppIntegrationProperties.Auth auth = properties.getAuth();
        if (!auth.isDevTestSharedPortalsEnabled()
                || environment.acceptsProfiles(Profiles.of("prod"))
                || !environment.acceptsProfiles(Profiles.of("dev-db", "test"))) {
            return false;
        }
        return normalizePhone(auth.getDevTestSharedPortalPhone()).equals(normalizePhone(normalizedPhone))
                && !normalizePhone(normalizedPhone).isBlank();
    }

    public boolean isInternalOtpIssuer(String issuer) {
        return issuer != null && issuer.equals(properties.getAuth().getJwtIssuer());
    }

    public boolean isAuthorizedForPortal(RoleName role, String normalizedPhone, boolean roleAssignedInDatabase) {
        return role != null && (roleAssignedInDatabase || isDevTestSharedPortalPhone(normalizedPhone));
    }

    private static String normalizePhone(String phone) {
        if (phone == null) return "";
        String digits = phone.replaceAll("\\D", "");
        return digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
    }
}
