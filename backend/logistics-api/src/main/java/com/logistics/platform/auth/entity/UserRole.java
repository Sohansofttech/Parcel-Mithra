package com.logistics.platform.auth.entity;

import com.logistics.platform.common.constants.RoleName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Read-only JPA projection of {@code public.user_roles}.
 */
@Entity
@Immutable
@Table(name = "user_roles")
public class UserRole {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, insertable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "role", nullable = false, insertable = false, updatable = false)
    private RoleName role;

    @Column(name = "assigned_by", insertable = false, updatable = false)
    private UUID assignedBy;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected UserRole() {
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public RoleName getRole() { return role; }
    public UUID getAssignedBy() { return assignedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
