-- Suggestions de rattachement de preuves (ADR 0165, ADR 0171) : l'analyse d'une
-- preuve par l'IA devient une tâche de fond.
--
-- Mesuré en préproduction (modèle local sur processeur) : 51 s pour un document de
-- quelques lignes, 182 s pour un document de 20 000 caractères, quand l'ingress coupe
-- à 60 s (504) pendant que le moteur termine l'appel dans le vide. La demande rend
-- désormais tout de suite l'analyse ; l'écran de la norme en lit l'état.
--
-- Une ligne par analyse : la preuve analysée, qui l'a demandée, son état, puis le
-- résultat (outcome, nombre de suggestions) ou la raison de l'échec. Ni le texte du
-- document ni la réponse de l'IA ne sont gardés ici : les suggestions les portent.
--
-- Au-delà de quinze minutes, une analyse encore RUNNING est une orpheline (moteur
-- redémarré pendant l'analyse) : elle passe en FAILED / EXPIRED à la lecture.
--
-- La colonne tenant_id suffit à l'isolement : la politique RLS commune est posée sur
-- toute table qui la porte (RlsSchema).

CREATE TABLE standard_evidence_analyses (
    id            UUID          NOT NULL,
    tenant_id     UUID          NOT NULL,
    adoption_id   UUID          NOT NULL,
    evidence_id   UUID          NOT NULL,
    requested_by  UUID          NOT NULL,
    status        VARCHAR(16)   NOT NULL,
    outcome       VARCHAR(32),
    proposed      INTEGER       NOT NULL DEFAULT 0,
    too_weak      INTEGER       NOT NULL DEFAULT 0,
    failure       VARCHAR(32),
    started_at    TIMESTAMPTZ   NOT NULL,
    finished_at   TIMESTAMPTZ,
    lock_version  BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT pk_standard_evidence_analyses PRIMARY KEY (id),
    CONSTRAINT ck_standard_evidence_analyses_status CHECK (status IN ('RUNNING', 'DONE', 'FAILED')),
    CONSTRAINT ck_standard_evidence_analyses_outcome CHECK (outcome IS NULL OR outcome IN
        ('PROPOSED', 'NOTHING_TO_PROPOSE', 'NO_CANDIDATE', 'NOT_A_DOCUMENT', 'DOCUMENT_UNREADABLE')),
    CONSTRAINT ck_standard_evidence_analyses_failure CHECK (failure IS NULL OR failure IN
        ('ERROR', 'SATURATED', 'TENANT_BUSY', 'EXPIRED')),
    CONSTRAINT ck_standard_evidence_analyses_finished CHECK ((status = 'RUNNING') = (finished_at IS NULL)),
    CONSTRAINT ck_standard_evidence_analyses_done CHECK ((status = 'DONE') = (outcome IS NOT NULL)),
    CONSTRAINT ck_standard_evidence_analyses_failed CHECK ((status = 'FAILED') = (failure IS NOT NULL)),
    CONSTRAINT ck_standard_evidence_analyses_counts CHECK (proposed >= 0 AND too_weak >= 0)
);

-- Une analyse en cours à la fois par preuve, même sous deux demandes concurrentes.
CREATE UNIQUE INDEX uq_standard_evidence_analyses_running
    ON standard_evidence_analyses (tenant_id, evidence_id)
    WHERE status = 'RUNNING';

-- L'espace d'une norme relit les analyses en cours de ses preuves.
CREATE INDEX ix_standard_evidence_analyses_adoption_running
    ON standard_evidence_analyses (tenant_id, adoption_id)
    WHERE status = 'RUNNING';
