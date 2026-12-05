-- ---------------------------------------------------------------------------
-- L'origine « projet DMAIC » entre dans la contrainte.
--
-- Une action de la fiche de résolution DMAIC ouvre son dossier CAPA (une CAPA
-- = une action). Ce dossier s'ouvrait sous `INTERNAL` — « Détection interne »,
-- la source qui n'adosse le dossier à AUCUN registre et que la V168 a cessé de
-- proposer pour cette raison même : la référence s'y tape à la main, et le
-- dossier reste orphelin de l'objet qui l'a fait naître.
--
-- `DMAIC_PROJECT` nomme l'origine réelle et porte le titre du projet en
-- référence, comme `QUALITY_OBJECTIVE` (V180) porte celle de l'objectif.
--
-- CONSÉQUENCE sans ce rattrapage : ouvrir une action de confinement ou une
-- action du plan d'amélioration échoue en base, toujours — la contrainte
-- refuserait la valeur que l'énumération Java vient d'admettre. Le motif s'est
-- déjà répété quatre fois (V135, V168, V180) : l'énumération avance, la
-- contrainte reste en arrière.
-- ---------------------------------------------------------------------------

ALTER TABLE capa_cases DROP CONSTRAINT chk_capa_cases_source;

ALTER TABLE capa_cases ADD CONSTRAINT chk_capa_cases_source CHECK (
    source_type IN ('NON_CONFORMITY', 'EXTERNAL_NON_CONFORMITY', 'AUDIT',
                    'COMPLAINT', 'INTERNAL', 'IOT_ALERT', 'SPC_ALERT',
                    'ANOMALY', 'RISK', 'QUALITY_OBJECTIVE', 'DMAIC_PROJECT',
                    'OTHER'));
