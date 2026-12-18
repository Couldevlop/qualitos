-- Approbation scellée hors de la GED (ADR 0168) : la preuve conservée sur la
-- version de la GED qui l'a reçue.
--
-- Une version reçoit au plus une approbation scellée. La preuve garde le contenu
-- approuvé sous sa forme canonique (l'empreinte se recalcule dessus), l'enveloppe
-- de signature hybride (plusieurs Ko : TEXT), la référence d'ancrage et les
-- signataires, figés tels qu'ils ont signé.
--
-- La colonne tenant_id suffit à l'isolement : la politique RLS commune est posée
-- sur toute table qui la porte (RlsSchema).

CREATE TABLE document_version_seals (
    id                  UUID          NOT NULL,
    tenant_id           UUID          NOT NULL,
    document_id         UUID          NOT NULL,
    document_version_id UUID          NOT NULL,
    version_number      INTEGER       NOT NULL,
    source              VARCHAR(30)   NOT NULL,
    source_id           UUID          NOT NULL,
    source_version      VARCHAR(20)   NOT NULL,
    sealed_hash         VARCHAR(64)   NOT NULL,
    sealed_content      TEXT          NOT NULL,
    seal_signature      TEXT          NOT NULL,
    anchor_tx_ref       VARCHAR(200)  NOT NULL,
    signatories_json    JSONB         NOT NULL,
    accepted_by         UUID          NOT NULL,
    accepted_at         TIMESTAMPTZ   NOT NULL,
    CONSTRAINT pk_document_version_seals PRIMARY KEY (id),
    CONSTRAINT uq_document_version_seals_version UNIQUE (document_version_id),
    CONSTRAINT ck_document_version_seals_source CHECK (source IN ('PROCEDURE')),
    CONSTRAINT ck_document_version_seals_hash CHECK (sealed_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT fk_document_version_seals_document FOREIGN KEY (document_id)
        REFERENCES documents (id) ON DELETE CASCADE,
    CONSTRAINT fk_document_version_seals_version FOREIGN KEY (document_version_id)
        REFERENCES document_versions (id) ON DELETE CASCADE
);

CREATE INDEX idx_document_version_seals_document ON document_version_seals (tenant_id, document_id);
