package com.openlab.qualitos.core.delegation.infrastructure;

import com.openlab.qualitos.core.delegation.domain.DelegateKind;
import com.openlab.qualitos.core.delegation.domain.DelegationScope;
import com.openlab.qualitos.core.delegation.domain.SessionEndReason;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** La ligne d'une session déléguée (migration V15). */
@Entity
@Table(name = "delegated_sessions")
@Getter
@Setter
@NoArgsConstructor
public class DelegatedSessionJpaEntity {

    @Id
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "tenant_name", length = 255)
    private String tenantName;

    @Column(name = "engagement_id", nullable = false, updatable = false)
    private UUID engagementId;

    @Column(name = "firm_id", nullable = false, updatable = false)
    private UUID firmId;

    @Column(name = "firm_name", length = 255)
    private String firmName;

    @Enumerated(EnumType.STRING)
    @Column(name = "firm_kind", nullable = false, length = 16)
    private DelegateKind firmKind;

    @Column(name = "consultant_id", nullable = false, updatable = false)
    private UUID consultantId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "consultant_name", length = 255)
    private String consultantName;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 16)
    private DelegationScope scope;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "ended_by")
    private UUID endedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "end_reason", length = 32)
    private SessionEndReason endReason;
}
