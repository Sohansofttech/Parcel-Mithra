package com.logistics.platform.vehicle.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Read-only JPA entity mapped to {@code public.vehicle_categories}.
 */
@Entity
@Immutable
@Table(name = "vehicle_categories")
public class VehicleCategory {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "code", nullable = false, unique = true, length = 40, insertable = false, updatable = false)
    private String code;

    @Column(name = "display_name", nullable = false, length = 100, insertable = false, updatable = false)
    private String displayName;

    @Column(name = "description", columnDefinition = "TEXT", insertable = false, updatable = false)
    private String description;

    @Column(name = "max_payload_kg", nullable = false, precision = 10, scale = 2, insertable = false, updatable = false)
    private BigDecimal maxPayloadKg;

    @Column(name = "cargo_length_ft", precision = 6, scale = 2, insertable = false, updatable = false)
    private BigDecimal cargoLengthFt;

    @Column(name = "cargo_width_ft", precision = 6, scale = 2, insertable = false, updatable = false)
    private BigDecimal cargoWidthFt;

    @Column(name = "cargo_height_ft", precision = 6, scale = 2, insertable = false, updatable = false)
    private BigDecimal cargoHeightFt;

    @Column(name = "sort_order", nullable = false, insertable = false, updatable = false)
    private short sortOrder;

    @Column(name = "is_active", nullable = false, insertable = false, updatable = false)
    private boolean isActive;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected VehicleCategory() {
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getDisplayName() { return displayName; }
    public String getDescription() { return description; }
    public BigDecimal getMaxPayloadKg() { return maxPayloadKg; }
    public BigDecimal getCargoLengthFt() { return cargoLengthFt; }
    public BigDecimal getCargoWidthFt() { return cargoWidthFt; }
    public BigDecimal getCargoHeightFt() { return cargoHeightFt; }
    public short getSortOrder() { return sortOrder; }
    public boolean isActive() { return isActive; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
