package com.openlab.qualitos.quality.docs.sealed.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** La preuve d'approbation scellée d'une version de la GED (V198). */
@Entity
@Table(name = "document_version_seals")
@Getter
@Setter
@NoArgsConstructor
public class SealedApprovalJpaEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "document_id", nullable = false, updatable = false)
    private UUID documentId;

    @Column(name = "document_version_id", nullable = false, updatable = false)
    private UUID documentVersionId;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Column(nullable = false, length = 30)
    private String source;

    @Column(name = "source_id", nullable = false)
    private UUID sourceId;

    @Column(name = "source_version", nullable = false, length = 20)
    private String sourceVersion;

    @Column(name = "sealed_hash", nullable = false, length = 64)
    private String sealedHash;

    @Column(name = "sealed_content", nullable = false, columnDefinition = "TEXT")
    private String sealedContent;

    @Column(name = "seal_signature", nullable = false, columnDefinition = "TEXT")
    private String sealSignature;

    @Column(name = "anchor_tx_ref", nullable = false, length = 200)
    private String anchorTxRef;

    // jsonb : sans @JdbcTypeCode(JSON), Hibernate 6 lie un VARCHAR que PostgreSQL refuse.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "signatories_json", nullable = false, columnDefinition = "jsonb")
    private String signatoriesJson;

    @Column(name = "accepted_by", nullable = false)
    private UUID acceptedBy;

    @Column(name = "accepted_at", nullable = false)
    private Instant acceptedAt;
}
