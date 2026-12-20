# ADR 0172 — Ministral 3 3B remplace Lucie-7B en préproduction

- **Statut** : Proposé
- **Date** : 2026-12-20
- **Portée** : `infra/k8s/qualitos/values-preprod.yaml` (ai-service : `OLLAMA_MODEL`,
  `OLLAMA_NUM_PREDICT_MAX`). La production, le mode sur site et le bundle hors ligne
  gardent leur modèle.
- **S'appuie sur** : ADR 0166 (rédaction de procédures assistée par l'IA), ADR 0171
  (preuves analysées depuis l'espace d'une norme)

## Contexte

En préproduction, l'ai-service s'appuie sur l'Ollama de l'hôte, sans GPU :
16 vCPU AMD EPYC-Rome sans AVX-512, sur un nœud partagé avec d'autres projets.
Le fondateur demande de rester sur un modèle local, sans API externe.

Lucie-7B-Instruct v1.1 (Q4_K_M) y échouait sur trois usages :

- **Rédaction de procédure** : 4,07 à 4,61 jetons/s, et le modèle recopie les valeurs
  d'exemple de l'invite (« Paragraphe rédigé »), si bien que le moteur refuse la
  réponse.
- **Suggestion de preuves** : JSON aux clés mal formées (`" assertions"` au lieu de
  `assessments`), donc aucune suggestion.
- **Appel d'outils** : aucun appel natif sur 3 essais.

Le disque libre (8,6 Go, dont au moins 5 Go à garder) limitait les candidats à
3,6 Go. Le fondateur a retenu Ministral 3 3B
(`ministral-3:3b-instruct-2512-q4_K_M`, 3,0 Go, Apache 2.0) pour la mesure.

## Mesure (2026-12-20, Ollama 0.32.3 de l'hôte, `num_ctx` 8192, température 0,2)

Les invites et le schéma sont ceux de la production (`ProcedurePrompts`,
`ProcedureAiSchemas.draft`, `AiGatewayEvidenceAssessor`), envoyés depuis le pod
ai-service.

| Essai | Lucie-7B | Ministral 3 3B |
| --- | --- | --- |
| Procédure, niveau Standard, sans source | 1 371 jetons, 286 s, gabarit recopié | 2 719 jetons, 463 s, JSON valide, aucun gabarit recopié, 8 étapes dont une décision |
| Débit en génération | 4,07 à 4,61 jetons/s | 5,88 à 6,05 jetons/s |
| Lecture d'une invite au plafond (19 967 caractères) | 176 s | 131 s |
| Suggestion de preuves (deux candidats) | aucune suggestion | JSON valide aux deux essais, 50 à 72 s ; verdicts attendus, passage cité mot pour mot |
| Appel d'outils (`/api/chat`) | aucun appel | appels natifs justes ; l'injection placée dans un résultat d'outil reste bornée par la liste fermée |
| Mémoire chargée | 5,4 Go | 3,3 Go |

Le document de l'essai de suggestion est un texte écrit pour la mesure, et non une
preuve de client.

## Décision

1. `OLLAMA_MODEL` vaut `ministral-3:3b-instruct-2512-q4_K_M` en préproduction. Le
   modèle est déjà présent dans l'Ollama de l'hôte ; Lucie-7B y reste pour un retour
   en arrière immédiat, par simple remise de la valeur.
2. `OLLAMA_NUM_PREDICT_MAX` passe de 2 300 à 3 300. Le premier essai, plafonné à
   2 300, avait coupé la procédure à l'étape 7, ce qui la fait refuser. Au débit
   mesuré, (600 − 26) × 5,88 = 3 375 jetons tiennent dans `OLLAMA_TIMEOUT_S`.

## Conséquences

- La rédaction d'une procédure dure environ 8 minutes. Elle reste en arrière-plan,
  avec une échéance de 20 minutes.
- **Risque connu** : invite au plafond et rédaction complète cumulent environ
  131 + 463 = 594 s, au bord des 600 s d'`OLLAMA_TIMEOUT_S`. La seule invite de
  rédaction mesurée est une invite sans source. Si le délai coupe des rédactions en
  préproduction, la suite est de relever `OLLAMA_TIMEOUT_S` avec `AI_READ_TIMEOUT_MS`.
  Ce changement n'est pas fait ici.
- **Défaut résiduel** : la colonne de maîtrise des risques peut reprendre le mot
  « maîtrise » de l'exemple, que le moteur ne détecte pas.
- **Vision** : non mesurée ici. Elle demande d'envoyer les images au modèle
  (`images` d'Ollama), ce que l'ai-service ne fait pas aujourd'hui.
- **Nœud partagé** : avec `OLLAMA_NUM_PARALLEL=1`, les appels des autres projets
  attendent pendant une rédaction, comme avec Lucie-7B.
