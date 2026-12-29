package com.logistics.platform.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Authenticated user identity and assigned roles resolved from Supabase JWT and user_roles.")
public record AuthMeResponse(
        UUID id,
        String fullName,
        String email,
        String phone,
        String accountStatus,
        List<String> roles,
        String primaryRole
) {
}
