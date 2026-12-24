-- L'INDICE DE CONFIANCE DU LIEN DU CATALOGUE, sur chaque suggestion (ADR 0175).
--
-- Une suggestion porte deux confiances, qui ne disent pas la même chose : celle du
-- catalogue (norm_clause_mapping.confidence) dit combien les deux clauses se
-- correspondent ; celle de l'IA (confidence) dit combien ce document répond à la
-- clause visée. Seule la seconde était gardée.
--
-- Figé au moment de l'analyse, comme le type du lien : le catalogue peut changer
-- après la décision. Nul pour les suggestions antérieures : l'écran n'affiche alors
-- que le type du lien.
ALTER TABLE standard_evidence_suggestions
    ADD COLUMN link_confidence INTEGER,
    ADD CONSTRAINT chk_evidence_suggestion_link_confidence
        CHECK (link_confidence IS NULL OR link_confidence BETWEEN 0 AND 100);
