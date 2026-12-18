package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

/** Une analyse restée sans proposition (V199) : la clé, et rien de ce que l'IA a dit. */
@Entity
@Table(name = "standard_evidence_unproposed_analyses",
        uniqueConstraints = @UniqueConstraint(name = "uk_evidence_unproposed_analysis",
                columnNames = {"tenant_id", "source_evidence_id", "target_standard_code", "target_clause_code",
                        "document_version_id"}))
public class UnproposedAnalysisJpaEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "source_evidence_id", nullable = false, updatable = false)
    private UUID sourceEvidenceId;

    @Column(name = "target_standard_code", nullable = false, length = 100, updatable = false)
    private String targetStandardCode;

    @Column(name = "target_clause_code", nullable = false, length = 30, updatable = false)
    private String targetClauseCode;

    @Column(name = "document_version_id", nullable = false, updatable = false)
    private UUID documentVersionId;

    @Column(name = "analyzed_at", nullable = false, updatable = false)
    private Instant analyzedAt;

    public UUID getId() { return id; }
    public void setId(UUID v) { this.id = v; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID v) { this.tenantId = v; }
    public UUID getSourceEvidenceId() { return sourceEvidenceId; }
    public void setSourceEvidenceId(UUID v) { this.sourceEvidenceId = v; }
    public String getTargetStandardCode() { return targetStandardCode; }
    public void setTargetStandardCode(String v) { this.targetStandardCode = v; }
    public String getTargetClauseCode() { return targetClauseCode; }
    public void setTargetClauseCode(String v) { this.targetClauseCode = v; }
    public UUID getDocumentVersionId() { return documentVersionId; }
    public void setDocumentVersionId(UUID v) { this.documentVersionId = v; }
    public Instant getAnalyzedAt() { return analyzedAt; }
    public void setAnalyzedAt(Instant v) { this.analyzedAt = v; }
}
