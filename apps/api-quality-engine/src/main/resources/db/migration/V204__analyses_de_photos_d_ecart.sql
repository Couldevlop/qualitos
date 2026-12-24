-- Défauts visibles sur la photo d'un écart, lus par le modèle local (ADR 0176).
--
-- Une ligne par analyse, menée en arrière-plan : la photo lue, qui l'a demandée, son
-- état, puis ce que l'IA dit voir (subject, defects en JSON) ou la raison de l'échec.
-- C'est une proposition : rien n'en est recopié sur la fiche. La photo n'est pas ici.
--
-- Photo supprimée, analyse supprimée : elle ne décrirait plus rien.
--
-- La colonne tenant_id suffit à l'isolement : la politique RLS commune est posée sur
-- toute table qui la porte (RlsSchema).

CREATE TABLE nc_photo_analyses (
    id            UUID          NOT NULL,
    tenant_id     UUID          NOT NULL,
    nc_id         UUID          NOT NULL,
    photo_id      UUID          NOT NULL,
    requested_by  UUID          NOT NULL,
    status        VARCHAR(16)   NOT NULL,
    subject       TEXT,
    defects       TEXT,
    failure       VARCHAR(32),
    started_at    TIMESTAMPTZ   NOT NULL,
    finished_at   TIMESTAMPTZ,
    lock_version  BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT pk_nc_photo_analyses PRIMARY KEY (id),
    CONSTRAINT fk_nc_photo_analyses_photo FOREIGN KEY (photo_id) REFERENCES nc_photos (id) ON DELETE CASCADE,
    CONSTRAINT ck_nc_photo_analyses_status CHECK (status IN ('RUNNING', 'DONE', 'FAILED')),
    CONSTRAINT ck_nc_photo_analyses_failure CHECK (failure IS NULL OR failure IN
        ('ERROR', 'UNUSABLE_ANSWER', 'EXTERNAL_PROVIDER', 'MODEL_WITHOUT_IMAGES', 'SATURATED', 'TENANT_BUSY',
         'EXPIRED')),
    CONSTRAINT ck_nc_photo_analyses_finished CHECK ((status = 'RUNNING') = (finished_at IS NULL)),
    CONSTRAINT ck_nc_photo_analyses_done CHECK
        ((status = 'DONE') = (subject IS NOT NULL) AND (subject IS NULL) = (defects IS NULL)),
    CONSTRAINT ck_nc_photo_analyses_failed CHECK ((status = 'FAILED') = (failure IS NOT NULL))
);

-- Une analyse en cours à la fois par photo, même sous deux demandes concurrentes.
CREATE UNIQUE INDEX uq_nc_photo_analyses_running
    ON nc_photo_analyses (tenant_id, photo_id)
    WHERE status = 'RUNNING';

CREATE INDEX ix_nc_photo_analyses_nc ON nc_photo_analyses (tenant_id, nc_id, started_at DESC);
