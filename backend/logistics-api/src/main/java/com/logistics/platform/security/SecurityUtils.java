package com.logistics.platform.security;

import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ForbiddenException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Security helper for extracting verified Supabase user identity and enforcing
 * resource ownership alongside Spring Security RBAC.
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static String getCurrentUserId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof Jwt jwt) {
            return jwt.getSubject();
        }
        return authentication.getName();
    }

    public static boolean hasRole(Authentication authentication, RoleName role) {
        if (authentication == null || role == null) {
            return false;
        }
        String target = "ROLE_" + role.name();
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> target.equals(authority.getAuthority()));
    }

    public static void assertOwnerOrAdmin(Authentication authentication, String ownerUserId) {
        if (hasRole(authentication, RoleName.SUPER_ADMIN)) {
            return;
        }
        String currentUserId = getCurrentUserId(authentication);
        if (currentUserId == null || ownerUserId == null || !currentUserId.equals(ownerUserId)) {
            throw new ForbiddenException("You do not have permission to access this resource.");
        }
    }
}
