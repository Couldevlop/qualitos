package com.openlab.qualitos.quality.procedure.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** Une procédure rédigée (V194). Le contenu et ses listes sont sérialisés en JSONB par {@link ProcedureMapper}. */
@Entity
@Table(name = "procedures")
public class ProcedureJpaEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 64)
    private String code;

    @Column(nullable = false, length = 300)
    private String titre;

    @Column(nullable = false, length = 300)
    private String organisation;

    @Column(name = "date_application", nullable = false, length = 64)
    private String dateApplication;

    @Column(nullable = false, length = 16)
    private String version;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false, length = 10, updatable = false)
    private String mode;

    // jsonb : sans @JdbcTypeCode(JSON), Hibernate 6 lie un VARCHAR que PostgreSQL refuse.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "criteria_json", nullable = false, columnDefinition = "jsonb")
    private String criteriaJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "sections_json", nullable = false, columnDefinition = "jsonb")
    private String sectionsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "notes_json", nullable = false, columnDefinition = "jsonb")
    private String notesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "sources_json", nullable = false, columnDefinition = "jsonb")
    private String sourcesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "revisions_json", nullable = false, columnDefinition = "jsonb")
    private String revisionsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "signatories_json", nullable = false, columnDefinition = "jsonb")
    private String signatoriesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "journal_json", nullable = false, columnDefinition = "jsonb")
    private String journalJson;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Column(name = "seal_signature", columnDefinition = "text")
    private String sealSignature;

    @Column(name = "anchor_tx_ref", length = 255)
    private String anchorTxRef;

    @Column(name = "sealed_hash", length = 64)
    private String sealedHash;

    @Column(name = "ged_document_id")
    private UUID gedDocumentId;

    @Column(name = "ged_document_code", length = 100)
    private String gedDocumentCode;

    @Column(name = "ged_published_version", length = 16)
    private String gedPublishedVersion;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Nul tant que la ligne n'est pas écrite : c'est ce qui la fait reconnaître comme neuve. */
    @Version
    @Column(name = "lock_version", nullable = false)
    private Long lockVersion;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getTitre() { return titre; }
    public void setTitre(String titre) { this.titre = titre; }
    public String getOrganisation() { return organisation; }
    public void setOrganisation(String organisation) { this.organisation = organisation; }
    public String getDateApplication() { return dateApplication; }
    public void setDateApplication(String dateApplication) { this.dateApplication = dateApplication; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public String getCriteriaJson() { return criteriaJson; }
    public void setCriteriaJson(String criteriaJson) { this.criteriaJson = criteriaJson; }
    public String getSectionsJson() { return sectionsJson; }
    public void setSectionsJson(String sectionsJson) { this.sectionsJson = sectionsJson; }
    public String getNotesJson() { return notesJson; }
    public void setNotesJson(String notesJson) { this.notesJson = notesJson; }
    public String getSourcesJson() { return sourcesJson; }
    public void setSourcesJson(String sourcesJson) { this.sourcesJson = sourcesJson; }
    public String getRevisionsJson() { return revisionsJson; }
    public void setRevisionsJson(String revisionsJson) { this.revisionsJson = revisionsJson; }
    public String getSignatoriesJson() { return signatoriesJson; }
    public void setSignatoriesJson(String signatoriesJson) { this.signatoriesJson = signatoriesJson; }
    public String getJournalJson() { return journalJson; }
    public void setJournalJson(String journalJson) { this.journalJson = journalJson; }
    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }
    public String getSealSignature() { return sealSignature; }
    public void setSealSignature(String sealSignature) { this.sealSignature = sealSignature; }
    public String getAnchorTxRef() { return anchorTxRef; }
    public void setAnchorTxRef(String anchorTxRef) { this.anchorTxRef = anchorTxRef; }
    public String getSealedHash() { return sealedHash; }
    public void setSealedHash(String sealedHash) { this.sealedHash = sealedHash; }
    public UUID getGedDocumentId() { return gedDocumentId; }
    public void setGedDocumentId(UUID gedDocumentId) { this.gedDocumentId = gedDocumentId; }
    public String getGedDocumentCode() { return gedDocumentCode; }
    public void setGedDocumentCode(String gedDocumentCode) { this.gedDocumentCode = gedDocumentCode; }
    public String getGedPublishedVersion() { return gedPublishedVersion; }
    public void setGedPublishedVersion(String gedPublishedVersion) { this.gedPublishedVersion = gedPublishedVersion; }
    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Long getLockVersion() { return lockVersion; }
    public void setLockVersion(Long lockVersion) { this.lockVersion = lockVersion; }
}
