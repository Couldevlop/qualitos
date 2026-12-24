package com.openlab.qualitos.quality.nonconformity.photoanalysis.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** L'analyse d'une photo d'écart (V204). La photo n'y est jamais. */
@Entity
@Table(name = "nc_photo_analyses")
@Getter
@Setter
public class PhotoAnalysisJpaEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "nc_id", nullable = false, updatable = false)
    private UUID ncId;

    @Column(name = "photo_id", nullable = false, updatable = false)
    private UUID photoId;

    @Column(name = "requested_by", nullable = false, updatable = false)
    private UUID requestedBy;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "subject", columnDefinition = "TEXT")
    private String subject;

    /** Les défauts, en JSON. */
    @Column(name = "defects", columnDefinition = "TEXT")
    private String defects;

    @Column(name = "failure", length = 32)
    private String failure;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Version
    @Column(name = "lock_version", nullable = false)
    private long lockVersion;
}
