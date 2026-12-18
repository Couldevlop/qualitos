package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Une version publiée de la GED déjà versée au corpus RAG du client (V195). Une
 * version publiée ne change plus : la verser une fois suffit. L'empreinte du texte
 * extrait garde la trace de ce qui a été indexé.
 */
@Entity
@Table(name = "procedure_rag_ingestions")
public class ProcedureRagIngestionJpaEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "document_version_id", nullable = false, updatable = false)
    private UUID documentVersionId;

    @Column(name = "content_sha256", nullable = false, length = 64)
    private String contentSha256;

    @Column(name = "ingested_at", nullable = false)
    private Instant ingestedAt;

    protected ProcedureRagIngestionJpaEntity() {
    }

    public ProcedureRagIngestionJpaEntity(UUID id, UUID tenantId, UUID documentVersionId, String contentSha256,
                                          Instant ingestedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.documentVersionId = documentVersionId;
        this.contentSha256 = contentSha256;
        this.ingestedAt = ingestedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getDocumentVersionId() {
        return documentVersionId;
    }

    public String getContentSha256() {
        return contentSha256;
    }

    public Instant getIngestedAt() {
        return ingestedAt;
    }
}
