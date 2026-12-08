-- LE PROJET D'ORIGINE SE DESIGNE PAR SON IDENTIFIANT, PAS PAR SON TITRE.
--
-- Suite de la V187, qui a fait entrer `DMAIC_PROJECT` dans la contrainte de
-- source et pose le TITRE du projet en reference.
--
-- Une action du plan d'actions d'un projet DMAIC ouvre son dossier CAPA avec
-- le TITRE du projet pour reference. Ce titre se modifie : le jour ou on le
-- corrige, tout renvoi vers le projet disparait, sans erreur et sans trace.
-- Deux projets peuvent aussi le partager, auquel cas aucun renvoi n'est sur.
--
-- La colonne porte donc l'identifiant, pose a l'ouverture. La reference reste
-- le titre : c'est elle qui s'affiche, et un identifiant ne se lit pas.
--
-- Nullable : la quasi-totalite des dossiers ne naissent pas d'un projet, et
-- ceux ouverts avant cette colonne n'ont pas de quoi la remplir -- ils gardent
-- le rapprochement par titre, qui reste en second recours.
ALTER TABLE capa_cases
    ADD COLUMN source_dmaic_project_id uuid;

-- Lire « les dossiers de ce projet » sans balayer la table du client.
CREATE INDEX idx_capa_cases_tenant_dmaic_project
    ON capa_cases (tenant_id, source_dmaic_project_id)
    WHERE source_dmaic_project_id IS NOT NULL;
