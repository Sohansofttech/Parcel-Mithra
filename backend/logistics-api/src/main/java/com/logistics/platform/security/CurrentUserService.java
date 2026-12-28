package com.logistics.platform.security;

import com.logistics.platform.common.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Resolves the authenticated Supabase Auth user UUID and email strictly from the verified JWT.
 * Never trusts client-supplied user IDs or mutable user_metadata role claims.
 */
@Component
public class CurrentUserService {

    public UUID requireUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof Jwt jwt)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Valid authentication token required.");
        }
        String sub = jwt.getSubject();
        if (sub == null || sub.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "JWT subject claim is missing.");
        }
        try {
            return UUID.fromString(sub);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "JWT subject claim is not a valid UUID.");
        }
    }

    public String getEmailOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            Object email = jwt.getClaims().get("email");
            if (email instanceof String s && !s.isBlank()) {
                return s;
            }
        }
        return null;
    }
}
