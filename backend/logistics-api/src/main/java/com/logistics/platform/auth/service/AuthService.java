package com.logistics.platform.auth.service;

import com.logistics.platform.auth.dto.AuthMeResponse;
import com.logistics.platform.auth.entity.Profile;
import com.logistics.platform.auth.entity.UserRole;
import com.logistics.platform.auth.repository.ProfileRepository;
import com.logistics.platform.auth.repository.UserRoleRepository;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.security.SecurityUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthService {

    private final ObjectProvider<ProfileRepository> profileRepositoryProvider;
    private final ObjectProvider<UserRoleRepository> userRoleRepositoryProvider;

    public AuthService(
            ObjectProvider<ProfileRepository> profileRepositoryProvider,
            ObjectProvider<UserRoleRepository> userRoleRepositoryProvider
    ) {
        this.profileRepositoryProvider = profileRepositoryProvider;
        this.userRoleRepositoryProvider = userRoleRepositoryProvider;
    }

    @Transactional(readOnly = true)
    public AuthMeResponse getAuthenticatedUser(Authentication authentication) {
        String subject = SecurityUtils.getCurrentUserId(authentication);
        if (subject == null || subject.isBlank()) {
            throw new ForbiddenException("Authenticated user identity is missing.");
        }

        UUID userId;
        try {
            userId = UUID.fromString(subject);
        } catch (IllegalArgumentException ex) {
            throw new ForbiddenException("Authenticated user subject is not a valid UUID.");
        }

        ProfileRepository profileRepo = profileRepositoryProvider.getIfAvailable();
        Profile profile = profileRepo != null ? profileRepo.findById(userId).orElse(null) : null;

        Set<String> resolvedRoles = new LinkedHashSet<>();
        UserRoleRepository roleRepo = userRoleRepositoryProvider.getIfAvailable();
        if (roleRepo != null) {
            for (UserRole ur : roleRepo.findByUserId(userId)) {
                if (ur.getRole() != null) {
                    resolvedRoles.add(ur.getRole().name());
                }
            }
        }

        // Fall back to verified JWT authorities if DB user_roles has no entries or DB is disabled
        if (resolvedRoles.isEmpty() && authentication != null) {
            for (GrantedAuthority authority : authentication.getAuthorities()) {
                String authName = authority.getAuthority();
                if (authName != null && authName.startsWith("ROLE_")) {
                    resolvedRoles.add(authName.substring("ROLE_".length()));
                }
            }
        }

        List<String> roles = List.copyOf(resolvedRoles);
        String primaryRole = resolvePrimaryRole(roles);

        String email = profile != null ? profile.getEmail() : extractEmailClaim(authentication);
        String fullName = profile != null ? profile.getFullName() : null;
        String phone = profile != null ? profile.getPhone() : null;
        String accountStatus = profile != null ? profile.getAccountStatus() : "ACTIVE";

        return new AuthMeResponse(userId, fullName, email, phone, accountStatus, roles, primaryRole);
    }

    private String resolvePrimaryRole(List<String> roles) {
        if (roles.contains(RoleName.SUPER_ADMIN.name())) return RoleName.SUPER_ADMIN.name();
        if (roles.contains(RoleName.DRIVER.name())) return RoleName.DRIVER.name();
        if (roles.contains(RoleName.CUSTOMER.name())) return RoleName.CUSTOMER.name();
        return roles.isEmpty() ? null : roles.get(0);
    }

    private String extractEmailClaim(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            Object emailClaim = jwt.getClaims().get("email");
            return emailClaim != null ? emailClaim.toString() : null;
        }
        return null;
    }
}
