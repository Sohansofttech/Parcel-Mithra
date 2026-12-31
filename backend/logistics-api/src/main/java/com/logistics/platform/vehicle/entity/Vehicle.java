package com.logistics.platform.vehicle.entity;

import com.logistics.platform.driver.entity.KycStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * JPA entity mapped to {@code public.vehicles} in Supabase PostgreSQL.
 */
@Entity
@Table(name = "vehicles")
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "driver_id", nullable = false, updatable = false)
    private UUID driverId;

    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    @Column(name = "registration_number", nullable = false, unique = true, length = 25)
    private String registrationNumber;

    @Column(name = "make", length = 80)
    private String make;

    @Column(name = "model", length = 80)
    private String model;

    @Column(name = "manufacture_year")
    private Short manufactureYear;

    @Column(name = "payload_capacity_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal payloadCapacityKg;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "compliance_status", nullable = false)
    private KycStatus complianceStatus = KycStatus.PENDING;

    @Column(name = "compliance_reviewed_at")
    private Instant complianceReviewedAt;

    @Column(name = "compliance_reviewed_by")
    private UUID complianceReviewedBy;

    @Column(name = "compliance_rejection_reason", length = 1000)
    private String complianceRejectionReason;

    @Column(name = "is_available", nullable = false)
    private boolean isAvailable = false;

    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Vehicle() {
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.complianceStatus == null) {
            this.complianceStatus = KycStatus.PENDING;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getDriverId() { return driverId; }
    public void setDriverId(UUID driverId) { this.driverId = driverId; }
    public UUID getCategoryId() { return categoryId; }
    public void setCategoryId(UUID categoryId) { this.categoryId = categoryId; }
    public String getRegistrationNumber() { return registrationNumber; }
    public void setRegistrationNumber(String registrationNumber) { this.registrationNumber = registrationNumber; }
    public String getMake() { return make; }
    public void setMake(String make) { this.make = make; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public Short getManufactureYear() { return manufactureYear; }
    public void setManufactureYear(Short manufactureYear) { this.manufactureYear = manufactureYear; }
    public BigDecimal getPayloadCapacityKg() { return payloadCapacityKg; }
    public void setPayloadCapacityKg(BigDecimal payloadCapacityKg) { this.payloadCapacityKg = payloadCapacityKg; }
    public KycStatus getComplianceStatus() { return complianceStatus; }
    public void setComplianceStatus(KycStatus complianceStatus) { this.complianceStatus = complianceStatus; }
    public Instant getComplianceReviewedAt() { return complianceReviewedAt; }
    public void setComplianceReviewedAt(Instant complianceReviewedAt) { this.complianceReviewedAt = complianceReviewedAt; }
    public UUID getComplianceReviewedBy() { return complianceReviewedBy; }
    public void setComplianceReviewedBy(UUID complianceReviewedBy) { this.complianceReviewedBy = complianceReviewedBy; }
    public String getComplianceRejectionReason() { return complianceRejectionReason; }
    public void setComplianceRejectionReason(String complianceRejectionReason) { this.complianceRejectionReason = complianceRejectionReason; }
    public boolean isAvailable() { return isAvailable; }
    public void setAvailable(boolean available) { isAvailable = available; }
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
