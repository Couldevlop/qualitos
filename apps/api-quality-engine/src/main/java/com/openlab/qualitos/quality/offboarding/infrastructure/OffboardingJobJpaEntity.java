package com.openlab.qualitos.quality.offboarding.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Ligne de {@code tenant_offboarding_jobs} (V192). */
@Entity
@Table(name = "tenant_offboarding_jobs")
public class OffboardingJobJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "target_tenant_id", nullable = false, updatable = false)
    private UUID targetTenantId;

    @Column(name = "kind", nullable = false, length = 16)
    private String kind;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "actor", length = 64)
    private String actor;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "result_json")
    private String resultJson;

    protected OffboardingJobJpaEntity() {
    }

    OffboardingJobJpaEntity(UUID id, UUID targetTenantId, String kind, String status, String actor,
                            Instant startedAt, Instant finishedAt, String failureReason, String resultJson) {
        this.id = id;
        this.targetTenantId = targetTenantId;
        this.kind = kind;
        this.status = status;
        this.actor = actor;
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
        this.failureReason = failureReason;
        this.resultJson = resultJson;
    }

    UUID getId() { return id; }
    UUID getTargetTenantId() { return targetTenantId; }
    String getKind() { return kind; }
    String getStatus() { return status; }
    String getActor() { return actor; }
    Instant getStartedAt() { return startedAt; }
    Instant getFinishedAt() { return finishedAt; }
    String getFailureReason() { return failureReason; }
    String getResultJson() { return resultJson; }
}
