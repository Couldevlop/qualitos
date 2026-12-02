-- LA MISE A JOUR DECLAREE, a cote de l'impact declare.
--
-- Repondre « oui » a « le PFMEA a-t-il ete impacte ? » n'engageait rien : la
-- cloture passait sans que le document ait bouge. Le verrou pose par
-- l'ADR 0148 ne tient que sur une proposition de revision EN ATTENTE, or
-- repondre « oui » n'en cree aucune -- elles naissent d'evenements, et
-- seulement pour un ecart rattache a un produit. Un ecart de service se
-- cloturait donc en declarant un impact qu'il n'avait pas traite.
--
-- La question qui manquait est celle que pose l'auditeur : « et l'avez-vous
-- mis a jour ? ». Elle n'est posee que si l'impact est declare, et c'est
-- elle, desormais, qui retient la cloture.
--
-- NULL, et non FALSE par defaut : les ecarts deja clos n'ont jamais eu la
-- question posee. Les marquer « non mis a jour » leur preterait une reponse
-- que personne n'a donnee, et le rapport 8D la lirait comme un aveu. NULL se
-- lit « non demande », et ne retient rien.
ALTER TABLE non_conformities
    ADD COLUMN IF NOT EXISTS pfmea_updated        BOOLEAN,
    ADD COLUMN IF NOT EXISTS control_plan_updated BOOLEAN;

COMMENT ON COLUMN non_conformities.pfmea_updated IS
    'Le PFMEA declare impacte a-t-il ete mis a jour ? NULL = question non posee (impact non declare, ou ecart anterieur a la regle).';
COMMENT ON COLUMN non_conformities.control_plan_updated IS
    'Le plan de surveillance declare impacte a-t-il ete mis a jour ? NULL = question non posee.';
