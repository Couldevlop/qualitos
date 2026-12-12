# Projet — à faire relire par un juriste

> **Projet de travail, sans valeur contractuelle en l'état.** Il pose la structure
> et les faits techniques ; la rédaction juridique, les choix de droit applicable
> et les clauses de responsabilité sont à reprendre par un juriste.

# Accord de traitement des données à caractère personnel (article 28 du RGPD)

Entre **[client]**, responsable du traitement (« le Client »), et **[éditeur]**,
sous-traitant (« l'Éditeur »).

## 1. Objet

Le présent accord encadre les traitements de données à caractère personnel que
l'Éditeur réalise pour le compte du Client dans le cadre du contrat
**[référence du contrat principal]** portant sur le logiciel QualitOS.

## 2. Deux situations distinctes

| | Plateforme SaaS | Installation sur site |
| --- | --- | --- |
| Qui héberge les données | L'Éditeur | Le Client, sur son infrastructure |
| L'Éditeur accède-t-il aux données ? | Oui, pour l'exploitation et le support | **Non, par défaut.** Il n'a pas d'accès distant. Un accès n'a lieu que si le Client l'ouvre pour un ticket (§6) |
| L'Éditeur est-il sous-traitant ? | Oui, pour l'hébergement, l'exploitation et le support | Seulement pendant un accès ouvert par le Client, ou s'il reçoit des données dans un ticket |

Les articles qui suivent s'appliquent à chaque situation dans la mesure où
l'Éditeur traite effectivement des données.

## 3. Description des traitements

| Élément | Contenu |
| --- | --- |
| Finalité | Gestion de la qualité du Client : non-conformités, actions correctives, audits, documents, indicateurs, formation |
| Catégories de personnes | Salariés et intervenants du Client ; contacts de ses fournisseurs et clients cités dans les dossiers ; auditeurs externes et consultants invités |
| Catégories de données | Identité et coordonnées professionnelles, rôle, journal des actions dans l'application, contenus saisis dans les dossiers et pièces jointes. **Données sensibles** : [aucune prévue / à préciser par le Client selon son secteur, ex. santé] |
| Durée | Durée du contrat, puis restitution et suppression (§10) |

## 4. Instructions

L'Éditeur ne traite les données que sur instruction documentée du Client. Le
présent accord et le contrat principal valent instructions. L'Éditeur informe le
Client s'il estime qu'une instruction enfreint la réglementation.

## 5. Confidentialité

Les personnes de l'Éditeur autorisées à traiter les données sont soumises à une
obligation de confidentialité.

## 6. Accès de l'Éditeur et de ses partenaires aux données du Client

- **Support** : en SaaS, l'accès d'un membre du support de l'Éditeur aux données
  du Client se fait par une session déléguée, ouverte sur demande, limitée dans
  le temps, journalisée dans la piste d'audit du Client et révocable par lui
  [sous réserve de la mise en service de cette fonction — voir ADR 0158].
- **Consultants partenaires** : un consultant d'un cabinet partenaire n'accède
  aux données du Client que si le Client l'a invité, dans les limites décrites
  dans la clause cadre partenaire (`clause-cadre-partenaire.md`).
- **Sur site** : aucun accès distant. Une intervention se fait par le Client, ou
  par un accès qu'il ouvre lui-même et ferme ensuite.

## 7. Sécurité

Mesures techniques et organisationnelles : voir annexe 1. Elles reprennent, pour
l'installation sur site, le guide de durcissement (`docs/onprem/guide-durcissement.md`) ;
les mesures qui y sont à la charge du site relèvent du Client.

## 8. Sous-traitants ultérieurs

- Liste en annexe 2 [hébergeur, fournisseur de modèle d'IA le cas échéant,
  messagerie transactionnelle…].
- L'Éditeur informe le Client de tout changement [30 jours] à l'avance ; le
  Client peut s'y opposer pour un motif légitime.
- **Fonctions d'IA** : en SaaS, le fournisseur de modèle utilisé pour un client
  est fixé par client et ne change pas sans lui (ADR 0102). Sur site, le modèle
  tourne sur l'infrastructure du Client, ou sur un serveur qu'il désigne.

## 9. Assistance au Client

L'Éditeur aide le Client, dans la mesure de ses moyens :

- à répondre aux demandes d'exercice de droits des personnes (accès,
  rectification, effacement…) ;
- à réaliser une analyse d'impact quand elle est requise ;
- à notifier une violation de données (§11).

## 10. Fin du contrat

- **SaaS** : à la fin du contrat, l'Éditeur restitue les données dans un format
  exploitable [préciser le format] sous [30 jours], puis les supprime, y compris
  des sauvegardes au terme de leur rétention [préciser]. Il en remet une
  attestation.
- **Sur site** : les données restent chez le Client ; l'Éditeur supprime celles
  qu'il aurait reçues dans des tickets.

## 11. Violation de données

L'Éditeur notifie au Client toute violation de données dont il a connaissance
dans un délai de **[48 heures]**, avec les informations dont il dispose
(nature, catégories et nombre approximatif de personnes et d'enregistrements,
conséquences probables, mesures prises).

## 12. Audit

Le Client peut vérifier le respect du présent accord, par un audit annuel
[sur préavis de 30 jours, à ses frais, par un auditeur tenu au secret]. L'Éditeur
met à disposition la documentation nécessaire.

## 13. Transferts hors de l'Union européenne

[À compléter selon l'hébergement et les sous-traitants retenus : aucun transfert
/ clauses contractuelles types / décision d'adéquation.]

## Annexes

1. Mesures techniques et organisationnelles de sécurité.
2. Liste des sous-traitants ultérieurs.
3. Contacts : délégué à la protection des données du Client et de l'Éditeur.

| | Client | Éditeur |
| --- | --- | --- |
| Nom, fonction | | |
| Date, signature | | |
