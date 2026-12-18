-- Rédaction de procédures assistée (ADR 0166) : l'alimentation du corpus RAG
-- depuis la GED passe en arrière-plan et retient ses échecs.
--
-- Avant : une version n'était inscrite qu'une fois versée ; un échec ne laissait
-- aucune trace, et toute la GED en attente était reproposée à chaque rédaction.
-- Désormais chaque tentative est inscrite : versée (INGESTED), elle n'est plus
-- reproposée ; en échec (FAILED), elle l'est à partir de next_attempt_at
-- (15 min, doublé à chaque échec), et plus du tout après 6 tentatives.
--
-- Les lignes existantes sont des versements aboutis. content_sha256 reste
-- obligatoire : vide tant qu'aucun versement n'a abouti.

ALTER TABLE procedure_rag_ingestions
    ADD COLUMN status          VARCHAR(16) NOT NULL DEFAULT 'INGESTED',
    ADD COLUMN attempts        INTEGER     NOT NULL DEFAULT 1,
    ADD COLUMN next_attempt_at TIMESTAMPTZ NULL,
    ADD CONSTRAINT ck_procedure_rag_ingestions_status CHECK (status IN ('INGESTED', 'FAILED')),
    ADD CONSTRAINT ck_procedure_rag_ingestions_attempts CHECK (attempts >= 1);
