-- Rédaction de procédures assistée (ADR 0166) : la génération par l'IA devient
-- une tâche de fond.
--
-- Mesuré en préprod : un client dont le fournisseur est un modèle local sur CPU
-- attend environ 91 s la réponse de /v1/ai/complete, et l'ingress coupe à 60 s
-- (504) pendant que le moteur termine l'appel dans le vide. La demande rend
-- désormais tout de suite l'identifiant d'une tâche ; l'écran en lit l'état.
--
-- Une ligne par tâche : qui l'a demandée, son état, la procédure créée quand elle
-- aboutit, le refus (type, statut, détail) quand elle échoue. Ni la commande ni
-- le contexte saisi ne sont gardés ici : la procédure créée les porte.
--
-- deadline_at : au-delà, une tâche encore EN_COURS est une orpheline (moteur
-- redémarré pendant la rédaction) et passe en ECHEC — à la lecture, et par le
-- balayage périodique. Elle ne reste jamais EN_COURS.
--
-- La colonne tenant_id suffit à l'isolement : la politique RLS commune est posée
-- sur toute table qui la porte (RlsSchema), et l'empreinte d'un client en fin de
-- contrat la découvre de même (ADR 0163).

CREATE TABLE procedure_generation_jobs (
    id            UUID          NOT NULL,
    tenant_id     UUID          NOT NULL,
    requested_by  UUID          NOT NULL,
    status        VARCHAR(16)   NOT NULL,
    procedure_id  UUID,
    error_type    VARCHAR(100),
    error_status  INTEGER,
    error_detail  VARCHAR(500),
    started_at    TIMESTAMPTZ   NOT NULL,
    deadline_at   TIMESTAMPTZ   NOT NULL,
    finished_at   TIMESTAMPTZ,
    lock_version  BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT pk_procedure_generation_jobs PRIMARY KEY (id),
    CONSTRAINT ck_procedure_generation_jobs_status CHECK (status IN ('EN_COURS', 'TERMINEE', 'ECHEC')),
    CONSTRAINT ck_procedure_generation_jobs_finished CHECK ((status = 'EN_COURS') = (finished_at IS NULL)),
    -- Seule une tâche aboutie désigne une procédure. Pas de clé étrangère : la
    -- tâche n'est qu'un accusé de réception, elle ne retient pas la procédure.
    CONSTRAINT ck_procedure_generation_jobs_done CHECK (status = 'TERMINEE' OR procedure_id IS NULL),
    CONSTRAINT ck_procedure_generation_jobs_failed CHECK ((status = 'ECHEC') = (error_type IS NOT NULL))
);

-- Une génération à la fois par demandeur, même sous deux demandes concurrentes.
CREATE UNIQUE INDEX uq_procedure_generation_jobs_running
    ON procedure_generation_jobs (tenant_id, requested_by)
    WHERE status = 'EN_COURS';

-- Le balayage des orphelines ne lit que les tâches en cours.
CREATE INDEX ix_procedure_generation_jobs_deadline
    ON procedure_generation_jobs (deadline_at)
    WHERE status = 'EN_COURS';
