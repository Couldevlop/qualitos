package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;

import java.sql.Types;
import java.time.Instant;
import java.util.UUID;

/** Persistance d'une suggestion de rattachement (V199). Les énumérations sont des chaînes. */
@Entity
@Table(name = "standard_evidence_suggestions",
        uniqueConstraints = @UniqueConstraint(name = "uk_evidence_suggestion_target",
                columnNames = {"tenant_id", "source_evidence_id", "target_standard_code", "target_clause_code"}))
public class EvidenceSuggestionJpaEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "source_evidence_id", nullable = false, updatable = false)
    private UUID sourceEvidenceId;

    @Column(name = "source_adoption_id", nullable = false, updatable = false)
    private UUID sourceAdoptionId;

    @Column(name = "source_standard_code", nullable = false, length = 100, updatable = false)
    private String sourceStandardCode;

    @Column(name = "source_clause_code", nullable = false, length = 30, updatable = false)
    private String sourceClauseCode;

    @Column(name = "document_id", nullable = false, updatable = false)
    private UUID documentId;

    @Column(name = "document_title", nullable = false, length = 500, updatable = false)
    private String documentTitle;

    @Column(name = "document_version_id", nullable = false, updatable = false)
    private UUID documentVersionId;

    @Column(name = "document_version_number", nullable = false, updatable = false)
    private int documentVersionNumber;

    @Column(name = "document_version_status", length = 20, updatable = false)
    private String documentVersionStatus;

    @Column(name = "document_signed", nullable = false, updatable = false)
    private boolean documentSigned;

    @Column(name = "document_content_hash", length = 64, updatable = false)
    private String documentContentHash;

    @Column(name = "target_adoption_id", nullable = false, updatable = false)
    private UUID targetAdoptionId;

    @Column(name = "target_standard_code", nullable = false, length = 100, updatable = false)
    private String targetStandardCode;

    @Column(name = "target_clause_code", nullable = false, length = 30, updatable = false)
    private String targetClauseCode;

    @Column(name = "link_type", nullable = false, length = 20, updatable = false)
    private String linkType;

    @Column(name = "link_confidence", updatable = false)
    private Integer linkConfidence;

    @Column(name = "verdict", length = 20, updatable = false)
    private String verdict;

    @Column(name = "confidence", updatable = false)
    private Integer confidence;

    @Column(name = "justification", columnDefinition = "TEXT", updatable = false)
    @JdbcTypeCode(Types.LONGVARCHAR)
    private String justification;

    @Column(name = "passage", columnDefinition = "TEXT", updatable = false)
    @JdbcTypeCode(Types.LONGVARCHAR)
    private String passage;

    @Column(name = "passage_page", updatable = false)
    private Integer passagePage;

    @Column(name = "missing_json", columnDefinition = "TEXT", updatable = false)
    @JdbcTypeCode(Types.LONGVARCHAR)
    private String missingJson;

    @Column(name = "text_truncated", nullable = false, updatable = false)
    private boolean textTruncated;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "refusal_reason", length = 30)
    private String refusalReason;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Verrou optimiste : deux décisions concurrentes sur la même suggestion (accepter
     * et refuser) ne peuvent pas aboutir toutes deux — la seconde échoue, et ce
     * qu'elle avait posé est annulé avec sa transaction.
     */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public UUID getId() { return id; }
    public void setId(UUID v) { this.id = v; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID v) { this.tenantId = v; }
    public UUID getSourceEvidenceId() { return sourceEvidenceId; }
    public void setSourceEvidenceId(UUID v) { this.sourceEvidenceId = v; }
    public UUID getSourceAdoptionId() { return sourceAdoptionId; }
    public void setSourceAdoptionId(UUID v) { this.sourceAdoptionId = v; }
    public String getSourceStandardCode() { return sourceStandardCode; }
    public void setSourceStandardCode(String v) { this.sourceStandardCode = v; }
    public String getSourceClauseCode() { return sourceClauseCode; }
    public void setSourceClauseCode(String v) { this.sourceClauseCode = v; }
    public UUID getDocumentId() { return documentId; }
    public void setDocumentId(UUID v) { this.documentId = v; }
    public String getDocumentTitle() { return documentTitle; }
    public void setDocumentTitle(String v) { this.documentTitle = v; }
    public UUID getDocumentVersionId() { return documentVersionId; }
    public void setDocumentVersionId(UUID v) { this.documentVersionId = v; }
    public int getDocumentVersionNumber() { return documentVersionNumber; }
    public void setDocumentVersionNumber(int v) { this.documentVersionNumber = v; }
    public String getDocumentVersionStatus() { return documentVersionStatus; }
    public void setDocumentVersionStatus(String v) { this.documentVersionStatus = v; }
    public boolean isDocumentSigned() { return documentSigned; }
    public void setDocumentSigned(boolean v) { this.documentSigned = v; }
    public String getDocumentContentHash() { return documentContentHash; }
    public void setDocumentContentHash(String v) { this.documentContentHash = v; }
    public UUID getTargetAdoptionId() { return targetAdoptionId; }
    public void setTargetAdoptionId(UUID v) { this.targetAdoptionId = v; }
    public String getTargetStandardCode() { return targetStandardCode; }
    public void setTargetStandardCode(String v) { this.targetStandardCode = v; }
    public String getTargetClauseCode() { return targetClauseCode; }
    public void setTargetClauseCode(String v) { this.targetClauseCode = v; }
    public String getLinkType() { return linkType; }
    public void setLinkType(String v) { this.linkType = v; }
    public String getVerdict() { return verdict; }
    public void setVerdict(String v) { this.verdict = v; }
    public Integer getLinkConfidence() { return linkConfidence; }
    public void setLinkConfidence(Integer v) { this.linkConfidence = v; }
    public Integer getConfidence() { return confidence; }
    public void setConfidence(Integer v) { this.confidence = v; }
    public String getJustification() { return justification; }
    public void setJustification(String v) { this.justification = v; }
    public String getPassage() { return passage; }
    public void setPassage(String v) { this.passage = v; }
    public Integer getPassagePage() { return passagePage; }
    public void setPassagePage(Integer v) { this.passagePage = v; }
    public String getMissingJson() { return missingJson; }
    public void setMissingJson(String v) { this.missingJson = v; }
    public boolean isTextTruncated() { return textTruncated; }
    public void setTextTruncated(boolean v) { this.textTruncated = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { this.status = v; }
    public String getRefusalReason() { return refusalReason; }
    public void setRefusalReason(String v) { this.refusalReason = v; }
    public UUID getDecidedBy() { return decidedBy; }
    public void setDecidedBy(UUID v) { this.decidedBy = v; }
    public Instant getDecidedAt() { return decidedAt; }
    public void setDecidedAt(Instant v) { this.decidedAt = v; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant v) { this.createdAt = v; }
    public Long getVersion() { return version; }
}
