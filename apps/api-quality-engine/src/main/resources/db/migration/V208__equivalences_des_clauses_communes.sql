-- LES CLAUSES COMMUNES ABSENTES DU CATALOGUE DE CORRESPONDANCES (ADR 0183).
--
-- V53 relie 4.1, 4.2, 5.1 à 5.3, 9.2, 9.3 et 10.2 entre ISO 9001, 14001, 45001, 22301 et
-- 27001, mais aucune clause du chapitre 7 : une preuve de compétences (7.2) posée sur l'une
-- n'était jamais proposée pour les autres.
--
-- Seules les clauses présentes dans les normes livrées sont reliées, d'après leur intitulé et
-- non leur numéro : l'amélioration continue est en 10.3, en 10.2 (22301) ou en 10.1 (27001).
-- 95 = même exigence, contenu propre à chaque norme (convention de V53 pour 5.2).
INSERT INTO norm_clause_mapping (source_standard_code, source_clause_code, target_standard_code, target_clause_code, relation_type, confidence, notes) VALUES
    -- Domaine d'application
    ('iso-9001', '4.3', 'iso-14001', '4.3', 'EQUIVALENT', 95, 'HLS — domaine d''application'),
    ('iso-9001', '4.3', 'iso-27001', '4.3', 'EQUIVALENT', 95, 'HLS — domaine d''application'),
    ('iso-14001', '4.3', 'iso-27001', '4.3', 'EQUIVALENT', 95, 'HLS — domaine d''application'),
    -- Système de management
    ('iso-9001', '4.4', 'iso-22301', '4.4', 'EQUIVALENT', 95, 'HLS — système de management'),
    ('iso-9001', '4.4', 'iso-27001', '4.4', 'EQUIVALENT', 95, 'HLS — système de management'),
    ('iso-22301', '4.4', 'iso-27001', '4.4', 'EQUIVALENT', 95, 'HLS — système de management'),
    -- Objectifs et planification
    ('iso-9001', '6.2', 'iso-14001', '6.2', 'EQUIVALENT', 95, 'HLS — objectifs et planification'),
    ('iso-9001', '6.2', 'iso-45001', '6.2', 'EQUIVALENT', 95, 'HLS — objectifs et planification'),
    ('iso-9001', '6.2', 'iso-22301', '6.2', 'EQUIVALENT', 95, 'HLS — objectifs et planification'),
    ('iso-9001', '6.2', 'iso-27001', '6.2', 'EQUIVALENT', 95, 'HLS — objectifs et planification'),
    ('iso-14001', '6.2', 'iso-45001', '6.2', 'EQUIVALENT', 95, 'HLS — objectifs et planification'),
    ('iso-14001', '6.2', 'iso-22301', '6.2', 'EQUIVALENT', 95, 'HLS — objectifs et planification'),
    ('iso-14001', '6.2', 'iso-27001', '6.2', 'EQUIVALENT', 95, 'HLS — objectifs et planification'),
    ('iso-45001', '6.2', 'iso-22301', '6.2', 'EQUIVALENT', 95, 'HLS — objectifs et planification'),
    ('iso-45001', '6.2', 'iso-27001', '6.2', 'EQUIVALENT', 95, 'HLS — objectifs et planification'),
    ('iso-22301', '6.2', 'iso-27001', '6.2', 'EQUIVALENT', 95, 'HLS — objectifs et planification'),
    -- Ressources
    ('iso-9001', '7.1', 'iso-22301', '7.1', 'EQUIVALENT', 100, 'HLS — ressources'),
    ('iso-9001', '7.1', 'iso-27001', '7.1', 'EQUIVALENT', 100, 'HLS — ressources'),
    ('iso-22301', '7.1', 'iso-27001', '7.1', 'EQUIVALENT', 100, 'HLS — ressources'),
    -- Compétences
    ('iso-9001', '7.2', 'iso-14001', '7.2', 'EQUIVALENT', 100, 'HLS — compétences'),
    ('iso-9001', '7.2', 'iso-45001', '7.2', 'EQUIVALENT', 100, 'HLS — compétences'),
    ('iso-9001', '7.2', 'iso-22301', '7.2', 'EQUIVALENT', 100, 'HLS — compétences'),
    ('iso-9001', '7.2', 'iso-27001', '7.2', 'EQUIVALENT', 100, 'HLS — compétences'),
    ('iso-14001', '7.2', 'iso-45001', '7.2', 'EQUIVALENT', 100, 'HLS — compétences'),
    ('iso-14001', '7.2', 'iso-22301', '7.2', 'EQUIVALENT', 100, 'HLS — compétences'),
    ('iso-14001', '7.2', 'iso-27001', '7.2', 'EQUIVALENT', 100, 'HLS — compétences'),
    ('iso-45001', '7.2', 'iso-22301', '7.2', 'EQUIVALENT', 100, 'HLS — compétences'),
    ('iso-45001', '7.2', 'iso-27001', '7.2', 'EQUIVALENT', 100, 'HLS — compétences'),
    ('iso-22301', '7.2', 'iso-27001', '7.2', 'EQUIVALENT', 100, 'HLS — compétences'),
    -- Sensibilisation
    ('iso-9001', '7.3', 'iso-45001', '7.3', 'EQUIVALENT', 95, 'HLS — sensibilisation'),
    ('iso-9001', '7.3', 'iso-27001', '7.3', 'EQUIVALENT', 95, 'HLS — sensibilisation'),
    ('iso-45001', '7.3', 'iso-27001', '7.3', 'EQUIVALENT', 95, 'HLS — sensibilisation'),
    -- Communication
    ('iso-9001', '7.4', 'iso-14001', '7.4', 'EQUIVALENT', 100, 'HLS — communication'),
    ('iso-9001', '7.4', 'iso-22301', '7.4', 'EQUIVALENT', 100, 'HLS — communication'),
    ('iso-14001', '7.4', 'iso-22301', '7.4', 'EQUIVALENT', 100, 'HLS — communication'),
    -- Informations documentées
    ('iso-9001', '7.5', 'iso-14001', '7.5', 'EQUIVALENT', 100, 'HLS — informations documentées'),
    ('iso-9001', '7.5', 'iso-45001', '7.5', 'EQUIVALENT', 100, 'HLS — informations documentées'),
    ('iso-9001', '7.5', 'iso-22301', '7.5', 'EQUIVALENT', 100, 'HLS — informations documentées'),
    ('iso-9001', '7.5', 'iso-27001', '7.5', 'EQUIVALENT', 100, 'HLS — informations documentées'),
    ('iso-14001', '7.5', 'iso-45001', '7.5', 'EQUIVALENT', 100, 'HLS — informations documentées'),
    ('iso-14001', '7.5', 'iso-22301', '7.5', 'EQUIVALENT', 100, 'HLS — informations documentées'),
    ('iso-14001', '7.5', 'iso-27001', '7.5', 'EQUIVALENT', 100, 'HLS — informations documentées'),
    ('iso-45001', '7.5', 'iso-22301', '7.5', 'EQUIVALENT', 100, 'HLS — informations documentées'),
    ('iso-45001', '7.5', 'iso-27001', '7.5', 'EQUIVALENT', 100, 'HLS — informations documentées'),
    ('iso-22301', '7.5', 'iso-27001', '7.5', 'EQUIVALENT', 100, 'HLS — informations documentées'),
    -- Planification et maîtrise opérationnelles
    ('iso-9001', '8.1', 'iso-14001', '8.1', 'EQUIVALENT', 95, 'HLS — planification et maîtrise opérationnelles'),
    ('iso-9001', '8.1', 'iso-45001', '8.1', 'EQUIVALENT', 95, 'HLS — planification et maîtrise opérationnelles'),
    ('iso-9001', '8.1', 'iso-22301', '8.1', 'EQUIVALENT', 95, 'HLS — planification et maîtrise opérationnelles'),
    ('iso-9001', '8.1', 'iso-27001', '8.1', 'EQUIVALENT', 95, 'HLS — planification et maîtrise opérationnelles'),
    ('iso-14001', '8.1', 'iso-45001', '8.1', 'EQUIVALENT', 95, 'HLS — planification et maîtrise opérationnelles'),
    ('iso-14001', '8.1', 'iso-22301', '8.1', 'EQUIVALENT', 95, 'HLS — planification et maîtrise opérationnelles'),
    ('iso-14001', '8.1', 'iso-27001', '8.1', 'EQUIVALENT', 95, 'HLS — planification et maîtrise opérationnelles'),
    ('iso-45001', '8.1', 'iso-22301', '8.1', 'EQUIVALENT', 95, 'HLS — planification et maîtrise opérationnelles'),
    ('iso-45001', '8.1', 'iso-27001', '8.1', 'EQUIVALENT', 95, 'HLS — planification et maîtrise opérationnelles'),
    ('iso-22301', '8.1', 'iso-27001', '8.1', 'EQUIVALENT', 95, 'HLS — planification et maîtrise opérationnelles'),
    -- Surveillance, mesure, analyse et évaluation
    ('iso-9001', '9.1', 'iso-14001', '9.1.1', 'EQUIVALENT', 95, 'HLS — surveillance, mesure, analyse et évaluation'),
    ('iso-9001', '9.1', 'iso-45001', '9.1', 'EQUIVALENT', 95, 'HLS — surveillance, mesure, analyse et évaluation'),
    ('iso-9001', '9.1', 'iso-22301', '9.1', 'EQUIVALENT', 95, 'HLS — surveillance, mesure, analyse et évaluation'),
    ('iso-9001', '9.1', 'iso-27001', '9.1', 'EQUIVALENT', 95, 'HLS — surveillance, mesure, analyse et évaluation'),
    ('iso-14001', '9.1.1', 'iso-45001', '9.1', 'EQUIVALENT', 95, 'HLS — surveillance, mesure, analyse et évaluation'),
    ('iso-14001', '9.1.1', 'iso-22301', '9.1', 'EQUIVALENT', 95, 'HLS — surveillance, mesure, analyse et évaluation'),
    ('iso-14001', '9.1.1', 'iso-27001', '9.1', 'EQUIVALENT', 95, 'HLS — surveillance, mesure, analyse et évaluation'),
    ('iso-45001', '9.1', 'iso-22301', '9.1', 'EQUIVALENT', 95, 'HLS — surveillance, mesure, analyse et évaluation'),
    ('iso-45001', '9.1', 'iso-27001', '9.1', 'EQUIVALENT', 95, 'HLS — surveillance, mesure, analyse et évaluation'),
    ('iso-22301', '9.1', 'iso-27001', '9.1', 'EQUIVALENT', 95, 'HLS — surveillance, mesure, analyse et évaluation'),
    -- Amélioration continue
    ('iso-9001', '10.3', 'iso-14001', '10.3', 'EQUIVALENT', 100, 'HLS — amélioration continue'),
    ('iso-9001', '10.3', 'iso-45001', '10.3', 'EQUIVALENT', 100, 'HLS — amélioration continue'),
    ('iso-9001', '10.3', 'iso-22301', '10.2', 'EQUIVALENT', 100, 'HLS — amélioration continue'),
    ('iso-9001', '10.3', 'iso-27001', '10.1', 'EQUIVALENT', 100, 'HLS — amélioration continue'),
    ('iso-14001', '10.3', 'iso-45001', '10.3', 'EQUIVALENT', 100, 'HLS — amélioration continue'),
    ('iso-14001', '10.3', 'iso-22301', '10.2', 'EQUIVALENT', 100, 'HLS — amélioration continue'),
    ('iso-14001', '10.3', 'iso-27001', '10.1', 'EQUIVALENT', 100, 'HLS — amélioration continue'),
    ('iso-45001', '10.3', 'iso-22301', '10.2', 'EQUIVALENT', 100, 'HLS — amélioration continue'),
    ('iso-45001', '10.3', 'iso-27001', '10.1', 'EQUIVALENT', 100, 'HLS — amélioration continue'),
    ('iso-22301', '10.2', 'iso-27001', '10.1', 'EQUIVALENT', 100, 'HLS — amélioration continue');

-- V53 reliait la non-conformité de l'ISO 9001 (10.2) à la clause 10.2 de l'ISO 22301, qui y est
-- l'amélioration continue : la non-conformité y porte le numéro 10.1.
UPDATE norm_clause_mapping
   SET target_clause_code = '10.1'
 WHERE source_standard_code = 'iso-9001' AND source_clause_code = '10.2'
   AND target_standard_code = 'iso-22301' AND target_clause_code = '10.2';
