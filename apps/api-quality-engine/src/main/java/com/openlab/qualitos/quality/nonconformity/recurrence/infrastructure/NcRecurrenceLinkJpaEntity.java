package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Le lien de récidive, tel qu'il est rangé (V188). */
@Entity
@Table(name = "nc_recurrence_links")
public class NcRecurrenceLinkJpaEntity {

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

    protected NcRecurrenceLinkJpaEntity() {
    }

    NcRecurrenceLinkJpaEntity(UUID id, UUID tenantId, UUID ncId, UUID previousNcId,
                              Instant declaredAt, UUID declaredById, String declaredByName) {
        this.id = id;
        this.tenantId = tenantId;
        this.ncId = ncId;
        this.previousNcId = previousNcId;
        this.declaredAt = declaredAt;
        this.declaredById = declaredById;
        this.declaredByName = declaredByName;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getNcId() { return ncId; }
    public UUID getPreviousNcId() { return previousNcId; }
    public Instant getDeclaredAt() { return declaredAt; }
    public UUID getDeclaredById() { return declaredById; }
    public String getDeclaredByName() { return declaredByName; }
}
