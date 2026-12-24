# ADR 0176 — Les défauts visibles sur la photo d'un écart, lus par le modèle local

- **Statut** : Proposé
- **Date** : 2026-12-24
- **Portée** : `api-quality-engine`, paquet `nonconformity/photoanalysis` et `aigateway` ;
  `ai-service`, `/v1/ai/complete` ; `apps/web`, fiche d'une non-conformité (D2).
- **S'appuie sur** : ADR 0081 (portée de lecture), ADR 0102 (fournisseur d'IA par client),
  ADR 0171 (analyses en arrière-plan)

## Contexte

La fiche d'une non-conformité proposait une analyse 5S d'une image choisie sur le poste :
un score par pilier, sans rapport avec le défaut constaté, et sans lien avec les pièces
jointes. Décision des fondateurs : analyser les **défauts**, sur la **photo jointe en
preuve**, avec le Ministral du cluster.

Mesures du 24 décembre 2026, `ministral-3:3b-instruct-2512-q4_K_M`, trois photos, sur un
poste de développement : 40 à 130 s par photo, JSON toujours valide, mais des défauts
**inventés** (fissure, déformation, impact).

Avec l'invite retenue ici, trois photos lues par l'Ollama de la préproduction, 55 à 66 s
chacune, JSON toujours conforme :

| Photo | Réponse | Confiance déclarée |
|---|---|---|
| Porte de voiture rayée | la rayure, sur une porte | 95 % |
| Roulement | aucun défaut | — |
| Manivelle de vélo rompue | « du métal et un morceau de bois », usure et bois déformé : objet et défauts faux | 95 et 85 % |

La confiance déclarée ne distingue donc pas une lecture juste d'une lecture fausse.

## Décision

1. **On analyse une photo déjà jointe**, JPEG ou PNG. L'écran n'a plus de sélecteur de
   fichier pour l'IA. Un document, une photo HEIC ou WebP sont refusés (422,
   `nc-photo-not-readable`) sans appeler le modèle.
2. **Le résultat est une proposition.** Il s'affiche avec la confiance que le modèle
   *déclare*, nommée ainsi parce qu'elle ne mesure rien (voir le tableau). L'écran dit que l'IA peut
   signaler un défaut inexistant. Rien n'est recopié sur la fiche.
3. **Le modèle ne reçoit que la photo**, ni le titre ni la description de l'écart, qui lui
   souffleraient le défaut à trouver. Sa réponse est contrainte par un schéma JSON, puis
   validée ; hors format, l'analyse échoue au lieu de montrer une liste amputée.
4. **Une photo ne part jamais chez un fournisseur externe.** Le caviardage des données
   personnelles ne lit que du texte. Un client épinglé sur Mistral ou Anthropic est refusé,
   sans repli sur le modèle local : ce serait contourner sa politique (ADR 0102). Sans
   politique, le modèle local est imposé.
5. **Une photo n'est envoyée qu'à un modèle qui la lit.** `ai-service` demande à Ollama les
   capacités du modèle installé ; sans `vision`, il refuse (415) et l'écran le dit. Les
   adaptateurs Mistral et Anthropic refusent toujours. Les valeurs de production et de
   l'on-premise installent Lucie-7B, un modèle de texte : l'analyse n'y est pas disponible
   tant que ce choix ne change pas.
6. **En arrière-plan**, sur un fil à part : la demande rend 202, l'écran relit toutes les
   cinq secondes, l'ingress coupant à 60 s. Une analyse à la fois par photo, trois par
   client, huit en file ; passé quinze minutes, une orpheline se lit expirée.
7. **Droits** : lancer demande `nc.photo`, comme joindre. Lire suit la portée de l'écart
   (ADR 0081), y compris dans le fil de fond.

## Conséquences

- Table `nc_photo_analyses` (V204), supprimée avec la photo ; la photo n'y est jamais, ni
  dans les journaux.
- L'analyse 5S reste au module 5S, qui garde sa passerelle ; elle quitte la fiche d'écart.
- Le modèle local sert aussi les rédactions, plus longues : une analyse peut attendre
  derrière l'une d'elles, et expirer.
- La qualité de lecture reste à juger en recette, sur de vraies photos d'écarts.

## Vérification

`PhotoAnalysisServiceTest`, `PhotoAnalysesOnPostgresTest`, `NcPhotosAdapterTest`,
`AiGatewayProviderRoutingTest`, `test_complete_image.py`,
`nc-photo-analysis.component.spec.ts`.
