-- Les dossiers qu'un verdict d'inefficacité avait privés de suite.
--
-- Juger une action « inefficace » rend son dossier au traitement : il repasse
-- IN_PROGRESS. Mais la ligne de l'action, elle, restait « faite ». Le dossier
-- se retrouvait « en cours » sans rien à mener -- un état que `deduireStatut`
-- ne produit jamais, puisque toutes les actions faites donnent RESOLVED, et
-- que seul `refleterAvancement` pouvait défaire, lui qui ne s'exécute qu'à la
-- modification d'une action.
--
-- L'écart, qui attend que ses dossiers soient exécutés, ne pouvait alors plus
-- se résoudre, et son refus nommait une action déjà terminée pendant que
-- l'écran des actions affirmait qu'il n'y en avait aucune d'ouverte.
--
-- La règle du domaine est celle de la réouverture manuelle, et elle est
-- ancienne : une CAPA EST une action (ADR 0135), on ne rend pas l'une au
-- traitement en laissant l'autre close. On applique ici au passé ce que les
-- deux chemins du verdict appliquent désormais au présent.
--
-- PÉRIMÈTRE STRICT : seulement les dossiers en cours dont AUCUNE action ne
-- reste à mener -- ceux-là, et eux seuls, sont dans l'impasse -- et dont la
-- dernière évaluation a conclu à l'inefficacité. Un dossier en cours qui porte
-- déjà une action à faire n'est pas concerné : il avance normalement.
UPDATE capa_actions a
   SET status       = 'IN_PROGRESS',
       completed_at = NULL,
       updated_at   = now()
 WHERE a.status = 'DONE'
   AND a.capa_id IN (
       SELECT c.id
         FROM capa_cases c
        WHERE c.status = 'IN_PROGRESS'
          -- Aucune action encore à mener : le dossier n'a plus de prise.
          AND NOT EXISTS (
              SELECT 1 FROM capa_actions x
               WHERE x.capa_id = c.id AND x.status <> 'DONE')
          -- Et il en porte au moins une : un dossier vide reste OPEN, il ne
          -- relève pas de ce rattrapage.
          AND EXISTS (
              SELECT 1 FROM capa_actions x WHERE x.capa_id = c.id)
          -- La dernière évaluation a conclu à l'inefficacité. On ne touche pas
          -- aux dossiers remis en cours pour une autre raison.
          AND (
              SELECT r.verdict
                FROM capa_effectiveness_reviews r
               WHERE r.capa_case_id = c.id
               ORDER BY r.reviewed_at DESC
               LIMIT 1
          ) = 'INEFFECTIVE'
   );
