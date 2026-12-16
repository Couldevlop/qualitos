package com.openlab.qualitos.core.offboarding.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Ligne de {@code tenant_offboardings} (V19). Colonne {@code target_tenant_id}
 * et non {@code tenant_id}, sans clé étrangère vers {@code tenants} : la
 * découverte des données d'un client se fait sur le nom {@code tenant_id}, et
 * ce dossier — certificat compris — doit survivre à l'effacement qu'il prouve.
 */
@Entity
@Table(name = "tenant_offboardings")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OffboardingJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "target_tenant_id", nullable = false, updatable = false)
    private UUID targetTenantId;

    @Column(name = "tenant_name", nullable = false)
    private String tenantName;

    @Column(name = "tenant_slug")
    private String tenantSlug;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "export_requested_at")
    private Instant exportRequestedAt;

    @Column(name = "export_requested_by")
    private UUID exportRequestedBy;

    @Column(name = "exported_at")
    private Instant exportedAt;

    @Column(name = "purge_not_before")
    private Instant purgeNotBefore;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "archive_json")
    private String archiveJson;

    @Column(name = "purge_started_at")
    private Instant purgeStartedAt;

    @Column(name = "purge_started_by")
    private UUID purgeStartedBy;

    @Column(name = "steps_json")
    private String stepsJson;

    @Column(name = "purged_at")
    private Instant purgedAt;

    @Column(name = "certificate_pdf")
    private byte[] certificatePdf;

    @Column(name = "certificate_sha256", length = 64)
    private String certificateSha256;

    @Column(name = "certificate_signature")
    private String certificateSignature;

    @Column(name = "certificate_anchor_ref")
    private String certificateAnchorRef;

    @Column(name = "certificate_issued_at")
    private Instant certificateIssuedAt;

    OffboardingJpaEntity(UUID id) {
        this.id = id;
    }
}
