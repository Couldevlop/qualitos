-- Rédaction de procédures assistée (ADR 0166).
--
-- Une ligne par procédure. Le contenu (sections), les sources montrées à
-- l'utilisateur, les notes de l'IA, l'historique des révisions, les signataires
-- et le journal vivent dans des colonnes JSONB : ils forment l'agrégat, ne se
-- lisent qu'avec lui et ne s'interrogent jamais isolément. Les critères de la
-- fenêtre y sont gardés par leurs CODES de listes fermées.
--
-- La colonne tenant_id suffit à l'isolement : la politique RLS commune est posée
-- sur toute table qui la porte (RlsSchema), et l'empreinte d'un client en fin de
-- contrat la découvre de même (ADR 0163).
--
-- lock_version : verrou optimiste. Deux relecteurs qui modifient la même
-- procédure ne s'écrasent pas en silence ; le second reçoit 409.

CREATE TABLE procedures (
    id                    UUID          NOT NULL,
    tenant_id             UUID          NOT NULL,
    code                  VARCHAR(64)   NOT NULL,
    titre                 VARCHAR(300)  NOT NULL,
    organisation          VARCHAR(300)  NOT NULL,
    date_application      VARCHAR(64)   NOT NULL,
    version               VARCHAR(16)   NOT NULL,
    status                VARCHAR(20)   NOT NULL,
    mode                  VARCHAR(10)   NOT NULL,
    criteria_json         JSONB         NOT NULL,
    sections_json         JSONB         NOT NULL,
    notes_json            JSONB         NOT NULL,
    sources_json          JSONB         NOT NULL,
    revisions_json        JSONB         NOT NULL,
    signatories_json      JSONB         NOT NULL,
    journal_json          JSONB         NOT NULL,
    content_hash          VARCHAR(64)   NOT NULL,
    seal_signature        TEXT,
    anchor_tx_ref         VARCHAR(255),
    sealed_hash           VARCHAR(64),
    ged_document_id       UUID,
    ged_document_code     VARCHAR(100),
    ged_published_version VARCHAR(16),
    created_by            UUID          NOT NULL,
    created_at            TIMESTAMPTZ   NOT NULL,
    updated_at            TIMESTAMPTZ   NOT NULL,
    lock_version          BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT pk_procedures PRIMARY KEY (id),
    -- Un code ne désigne qu'une procédure chez un client : le code est modifiable
    -- à la main, et deux procédures de même code se confondraient dans la GED.
    CONSTRAINT uq_procedures_code UNIQUE (tenant_id, code),
    CONSTRAINT ck_procedures_status CHECK (status IN ('BROUILLON', 'MODIF', 'VALIDE', 'SIGNATURE', 'APPROUVE')),
    CONSTRAINT ck_procedures_mode CHECK (mode IN ('AI', 'LOCAL'))
);

CREATE INDEX idx_procedures_tenant_updated ON procedures (tenant_id, updated_at DESC);
