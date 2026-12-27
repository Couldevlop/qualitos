-- Panneau d'étape PDCA (ADR 0178) : chaque phase consigne ce qui lui est propre.
-- Tout est facultatif : les étapes déjà ouvertes restent lisibles sans reprise.
ALTER TABLE pdca_steps
    ADD COLUMN main_cause     TEXT,
    ADD COLUMN comments       TEXT,
    ADD COLUMN action_taken   TEXT,
    ADD COLUMN implemented_on DATE,
    ADD COLUMN baseline_value NUMERIC(18, 4),
    ADD COLUMN target_value   NUMERIC(18, 4),
    ADD COLUMN measured_value NUMERIC(18, 4),
    ADD COLUMN measure_unit   VARCHAR(20),
    ADD COLUMN act_decision   VARCHAR(20),
    ADD COLUMN follow_up      TEXT,
    ADD CONSTRAINT ck_pdca_steps_act_decision
        CHECK (act_decision IN ('STANDARDIZE', 'ADJUST', 'ABANDON'));

-- Une étape porte désormais jusqu'à cinq documents. Le plafond se tient en
-- verrouillant la ligne de l'étape pendant le compte et l'insertion.
ALTER TABLE pdca_step_evidences DROP CONSTRAINT uq_pdca_step_evidences_step;

-- La contrainte portait l'index de step_id, dont se servent le compte des
-- documents et la suppression en cascade depuis l'étape.
CREATE INDEX ix_pdca_step_evidences_step ON pdca_step_evidences (step_id);
