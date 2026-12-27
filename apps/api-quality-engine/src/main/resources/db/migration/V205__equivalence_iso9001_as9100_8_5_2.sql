-- ISO 9001 §8.5.2 ET AS9100 §8.5.2 : LA MÊME CLAUSE (ADR 0177).
--
-- Une preuve posée sur l'une n'était jamais proposée pour l'autre : V53 ne porte aucun
-- lien entre elles. Une seule ligne suffit, une équivalence se lit dans les deux sens.
--
-- « 8.5.2 » est une exigence de la clause 8.5 pour iso-9001 (V57) et une clause pour
-- as9100 (V52) : les colonnes *_clause_code portent l'un ou l'autre de ces codes.
INSERT INTO norm_clause_mapping (source_standard_code, source_clause_code, target_standard_code, target_clause_code, relation_type, confidence, notes) VALUES
    ('iso-9001', '8.5.2', 'as9100', '8.5.2', 'EQUIVALENT', 100, 'Même clause : identification et traçabilité');
