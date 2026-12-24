# SMSI QualitOS — socle documentaire

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-11 | RSSI (à désigner) | Projet — à valider par la direction |

Ce dossier porte le système de management de la sécurité de l'information
(SMSI) **de l'éditeur** QualitOS, au sens d'ISO/IEC 27001:2022. Il ne décrit pas
ce que le produit offre à ses clients pour leur propre conformité (modules RGPD,
NIS2, Standards Hub) : ces modules ne prouvent rien sur l'éditeur.

## Règle de rédaction

Chaque affirmation renvoie à une preuve du dépôt (chemin entre accents graves),
à une décision de la direction, ou porte l'une des deux mentions :

- **« à décider »** : un choix de la direction est attendu ;
- **« à produire »** : le document ou l'enregistrement n'existe pas encore.

Les cibles de `CLAUDE.md` et de `docs/spec/security.md` (Vault, SIEM, OPA,
99,95 %, RPO < 5 min) sont des **intentions**, pas un état. Elles ne sont jamais
citées ici comme mesures en place.

## Contexte qui conditionne tous les documents

- QualitOS tourne **uniquement en préproduction**, sur un k3s à nœud unique.
  Il n'existe pas de production (retirée le 2026-08-15, voir
  `docs/adr/0058-exploitation-de-la-production.md`).
- Hébergement : **Hetzner, Allemagne** (déclaration de la direction). Le centre
  de données exact est une **question ouverte**.
- Décision de la direction : **pas de copie hors serveur sur S3**. La copie hors
  serveur par un autre moyen est reportée (« plus tard ») : risque accepté
  temporairement, voir `03-registre-risques.md`.
- Le dépôt GitHub est **public**.

## Index

| Document | Exigence couverte |
| --- | --- |
| [`00-perimetre-smsi.md`](00-perimetre-smsi.md) | Clauses 4.1 à 4.3 : contexte, parties intéressées, périmètre |
| [`01-politique-securite.md`](01-politique-securite.md) | Clause 5.2, mesure 5.1 : PSSI et politiques thématiques |
| [`02-methode-analyse-risques.md`](02-methode-analyse-risques.md) | Clauses 6.1.2 et 8.2 : méthode, échelles, critères d'acceptation |
| [`03-registre-risques.md`](03-registre-risques.md) | Clauses 6.1.2, 6.1.3, 8.2, 8.3 : registre initial et traitement |
| [`04-declaration-applicabilite.md`](04-declaration-applicabilite.md) | Clause 6.1.3 d) : déclaration d'applicabilité (93 mesures) |
| [`05-sous-traitants.md`](05-sous-traitants.md) | Mesures 5.19 à 5.23 : fournisseurs et sous-traitants ultérieurs |
| [`06-plan-reponse-incidents.md`](06-plan-reponse-incidents.md) | Mesures 5.24 à 5.28, 6.8 : réponse aux incidents |
| [`07-faq-questionnaires-dsi.md`](07-faq-questionnaires-dsi.md) | Réponses aux questionnaires sécurité des clients |
| [`08-dossier-dsi.md`](08-dossier-dsi.md) | Documents à remettre à la DSI d'un client, avec leur état |
| [`preuves/`](preuves/README.md) | Enregistrements : tests de restauration, revues, incidents |

Documents liés, hors de ce dossier : les projets de DPA, de clause contrat
partenaire et de licence sont **en cours de rédaction (docs/contrats/)**.

## Maîtrise documentaire (clause 7.5)

- Chaque document porte en tête sa version, sa date, son propriétaire et son
  statut.
- Une modification passe par une demande de fusion ; l'historique git tient
  lieu de journal des versions.
- Approbation : la direction valide chaque document en passant son statut à
  « Approuvé » avec la date. **À produire** : la première approbation.
- Revue : au moins une fois par an, et après tout incident significatif ou
  changement d'hébergement.
- **À décider** : la diffusion. Le dépôt étant public, ces documents le sont
  aussi tant que la direction n'a pas rendu le dépôt privé ou déplacé le SMSI.
