package com.logistics.platform.security;

import com.logistics.platform.common.constants.RoleName;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Maps Supabase JWT {@code app_metadata.role} (or {@code user_role}) into Spring Security
 * {@code ROLE_<NAME>} authorities without trusting mutable client {@code user_metadata}.
 */
public class SupabaseJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Collection<GrantedAuthority> authorities = extractAuthorities(jwt);
        return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
    }

    private Collection<GrantedAuthority> extractAuthorities(Jwt jwt) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        String roleClaim = resolveRoleClaim(jwt);
        if (roleClaim != null) {
            String normalized = roleClaim.trim().toUpperCase(Locale.ROOT);
            for (RoleName role : RoleName.values()) {
                if (role.name().equals(normalized)) {
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + role.name()));
                    break;
                }
            }
        }
        return authorities;
    }

    private String resolveRoleClaim(Jwt jwt) {
        Object appMetadata = jwt.getClaims().get("app_metadata");
        if (appMetadata instanceof Map<?, ?> map) {
            Object role = map.get("role");
            if (role instanceof String roleStr && !roleStr.isBlank()) {
                return roleStr;
            }
        }
        Object directRole = jwt.getClaims().get("user_role");
        if (directRole instanceof String roleStr && !roleStr.isBlank()) {
            return roleStr;
        }
        return null;
    }
}
