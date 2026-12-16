-- Fin de contrat d'un client (ADR 0163) : un dossier par client, de l'export
-- à l'effacement certifié.
--
-- target_tenant_id, et non tenant_id : la découverte des données d'un client
-- (bibliothèque tenant-footprint) suit la colonne tenant_id, et ce dossier --
-- certificat compris -- doit survivre à l'effacement qu'il prouve. Pas de clé
-- étrangère vers tenants pour la même raison.
CREATE TABLE tenant_offboardings (
    id                     UUID         PRIMARY KEY,
    target_tenant_id       UUID         NOT NULL,
    tenant_name            VARCHAR(255) NOT NULL,
    tenant_slug            VARCHAR(255),
    status                 VARCHAR(20)  NOT NULL,
    export_requested_at    TIMESTAMPTZ,
    export_requested_by    UUID,
    exported_at            TIMESTAMPTZ,
    purge_not_before       TIMESTAMPTZ,
    failure_reason         VARCHAR(500),
    archive_json           TEXT,
    purge_started_at       TIMESTAMPTZ,
    purge_started_by       UUID,
    steps_json             TEXT,
    purged_at              TIMESTAMPTZ,
    certificate_pdf        BYTEA,
    certificate_sha256     VARCHAR(64),
    certificate_signature  TEXT,
    certificate_anchor_ref VARCHAR(255),
    certificate_issued_at  TIMESTAMPTZ,
    CONSTRAINT uq_tenant_offboardings_target UNIQUE (target_tenant_id),
    CONSTRAINT ck_tenant_offboardings_status
        CHECK (status IN ('EXPORTING', 'EXPORT_FAILED', 'EXPORT_READY', 'PURGING', 'PURGED'))
);
