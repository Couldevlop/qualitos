package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** La ligne du registre des liens de recidive. */
@Entity
@Table(name = "nc_recurrence_links")
public class RecurrenceLinkJpaEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "nc_id", nullable = false)
    private UUID ncId;

    @Column(name = "previous_nc_id", nullable = false)
    private UUID previousNcId;

    @Column(name = "declared_by", nullable = false)
    private UUID declaredBy;

    @Column(name = "declared_at", nullable = false)
    private Instant declaredAt;

    protected RecurrenceLinkJpaEntity() {
    }

    RecurrenceLinkJpaEntity(UUID id, UUID tenantId, UUID ncId, UUID previousNcId,
                            UUID declaredBy, Instant declaredAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.ncId = ncId;
        this.previousNcId = previousNcId;
        this.declaredBy = declaredBy;
        this.declaredAt = declaredAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getNcId() {
        return ncId;
    }

    public UUID getPreviousNcId() {
        return previousNcId;
    }

    public UUID getDeclaredBy() {
        return declaredBy;
    }

    public Instant getDeclaredAt() {
        return declaredAt;
    }
}
