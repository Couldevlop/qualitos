package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Une version publiée de la GED et son versement au corpus RAG du client (V195,
 * V197). Une version publiée ne change plus : versée une fois, elle n'est plus
 * reproposée. Un échec garde son nombre de tentatives et sa prochaine échéance.
 * L'empreinte du texte extrait garde la trace de ce qui a été indexé.
 */
@Entity
@Table(name = "procedure_rag_ingestions")
public class ProcedureRagIngestionJpaEntity {

    static final String INGESTED = "INGESTED";
    static final String FAILED = "FAILED";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "document_version_id", nullable = false, updatable = false)
    private UUID documentVersionId;

    /** L'empreinte du texte versé ; vide tant qu'aucun versement n'a abouti. */
    @Column(name = "content_sha256", nullable = false, length = 64)
    private String contentSha256 = "";

    /** La dernière tentative. */
    @Column(name = "ingested_at", nullable = false)
    private Instant ingestedAt;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    protected ProcedureRagIngestionJpaEntity() {
    }

    public ProcedureRagIngestionJpaEntity(UUID id, UUID tenantId, UUID documentVersionId) {
        this.id = id;
        this.tenantId = tenantId;
        this.documentVersionId = documentVersionId;
    }

    /** Versée : plus jamais reproposée. */
    public void ingested(String sha256, Instant at) {
        status = INGESTED;
        contentSha256 = sha256;
        ingestedAt = at;
        attempts++;
        nextAttemptAt = null;
    }

    /** Un échec de plus ; la version n'est reproposée qu'à partir de {@code next}. */
    public void failed(Instant at, Instant next) {
        status = FAILED;
        ingestedAt = at;
        attempts++;
        nextAttemptAt = next;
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

    public String getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }
}
