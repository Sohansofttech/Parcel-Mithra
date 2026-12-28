package com.logistics.platform.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/**
 * Read-only JPA projection of the shared {@code profiles} table (1:1 with Supabase {@code auth.users.id}).
 * Shared identity writes belong to the Auth module; domain modules must not mutate shared profile fields here.
 */
@Entity
@Immutable
@Table(name = "profiles")
public class Profile {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "full_name", nullable = false, length = 150, insertable = false, updatable = false)
    private String fullName;

    @Column(name = "email", length = 255, insertable = false, updatable = false)
    private String email;

    @Column(name = "phone", length = 20, insertable = false, updatable = false)
    private String phone;

    @Column(name = "avatar_path", insertable = false, updatable = false)
    private String avatarPath;

    @Column(name = "account_status", nullable = false, insertable = false, updatable = false)
    private String accountStatus;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected Profile() {
    }

    public UUID getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getAvatarPath() {
        return avatarPath;
    }

    public String getAccountStatus() {
        return accountStatus;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
