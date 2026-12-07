package com.openlab.qualitos.quality.supplier.ncrecurrence.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Un lien de récidive déclaré entre deux écarts fournisseur. */
@Entity
@Table(name = "supplier_nc_recurrence_links")
public class SupplierNcRecurrenceLinkJpaEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "nc_id", nullable = false)
    private UUID ncId;

    @Column(name = "previous_nc_id", nullable = false)
    private UUID previousNcId;

    @Column(name = "declared_at", nullable = false)
    private Instant declaredAt;

    @Column(name = "declared_by_id")
    private UUID declaredById;

    @Column(name = "declared_by_name", length = 255)
    private String declaredByName;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public UUID getNcId() { return ncId; }
    public void setNcId(UUID ncId) { this.ncId = ncId; }
    public UUID getPreviousNcId() { return previousNcId; }
    public void setPreviousNcId(UUID previousNcId) { this.previousNcId = previousNcId; }
    public Instant getDeclaredAt() { return declaredAt; }
    public void setDeclaredAt(Instant declaredAt) { this.declaredAt = declaredAt; }
    public UUID getDeclaredById() { return declaredById; }
    public void setDeclaredById(UUID declaredById) { this.declaredById = declaredById; }
    public String getDeclaredByName() { return declaredByName; }
    public void setDeclaredByName(String declaredByName) { this.declaredByName = declaredByName; }
}
