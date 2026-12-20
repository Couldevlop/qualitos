package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/** Une analyse de preuve menée en arrière-plan (V202). */
@Entity
@Table(name = "standard_evidence_analyses")
public class EvidenceAnalysisJpaEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "adoption_id", nullable = false, updatable = false)
    private UUID adoptionId;

    @Column(name = "evidence_id", nullable = false, updatable = false)
    private UUID evidenceId;

    @Column(name = "requested_by", nullable = false, updatable = false)
    private UUID requestedBy;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "outcome", length = 32)
    private String outcome;

    @Column(name = "proposed", nullable = false)
    private int proposed;

    @Column(name = "too_weak", nullable = false)
    private int tooWeak;

    @Column(name = "failure", length = 32)
    private String failure;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Version
    @Column(name = "lock_version", nullable = false)
    private long lockVersion;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public UUID getAdoptionId() { return adoptionId; }
    public void setAdoptionId(UUID adoptionId) { this.adoptionId = adoptionId; }
    public UUID getEvidenceId() { return evidenceId; }
    public void setEvidenceId(UUID evidenceId) { this.evidenceId = evidenceId; }
    public UUID getRequestedBy() { return requestedBy; }
    public void setRequestedBy(UUID requestedBy) { this.requestedBy = requestedBy; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getOutcome() { return outcome; }
    public void setOutcome(String outcome) { this.outcome = outcome; }
    public int getProposed() { return proposed; }
    public void setProposed(int proposed) { this.proposed = proposed; }
    public int getTooWeak() { return tooWeak; }
    public void setTooWeak(int tooWeak) { this.tooWeak = tooWeak; }
    public String getFailure() { return failure; }
    public void setFailure(String failure) { this.failure = failure; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
    public long getLockVersion() { return lockVersion; }
    public void setLockVersion(long lockVersion) { this.lockVersion = lockVersion; }
}
