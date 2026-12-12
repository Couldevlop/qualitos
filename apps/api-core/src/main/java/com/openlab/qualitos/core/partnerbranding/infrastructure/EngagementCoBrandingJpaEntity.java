package com.openlab.qualitos.core.partnerbranding.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** La décision d'un client sur la marque d'un cabinet, pour un accord (migration V17). */
@Entity
@Table(name = "partner_engagement_cobrandings")
@Getter
@Setter
@NoArgsConstructor
public class EngagementCoBrandingJpaEntity {

    @Id
    @Column(name = "engagement_id", updatable = false, nullable = false)
    private UUID engagementId;

    @Column(name = "tenant_id", updatable = false, nullable = false)
    private UUID tenantId;

    @Column(name = "allowed", nullable = false)
    private boolean allowed;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decided_at", nullable = false)
    private Instant decidedAt;
}
