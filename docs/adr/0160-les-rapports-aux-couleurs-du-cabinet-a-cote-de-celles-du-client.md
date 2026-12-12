# ADR 0160 — Les rapports aux couleurs du cabinet, à côté de celles du client, si le client l'accepte

- **Statut** : accepté
- **Date** : 2026-12-12
- **Portée** : `api-core` (nouveau module `partnerbranding`, migration `V17`),
  `api-quality-engine` (export PDF signé des tableaux de bord), `apps/web`
  (fiche d'un cabinet dans la console de l'éditeur, écran « Cabinets » du client).
- **Remplace en partie** : l'ADR 0125, pour sa section « Ce que cette décision
  n'ajoute pas » (pas de thème, pas de couleurs, pas de logo). Le reste de
  l'ADR 0125 — l'identité légale et postale du cabinet — est inchangé.
- **S'appuie sur** : l'ADR 0158 (session déléguée d'un consultant chez un client).

## Contexte

L'ADR 0125 refusait au cabinet toute image de marque : « Un client a un espace à
habiller ; un cabinet n'en a pas. » Des colonnes de marque **qui ne
s'afficheraient nulle part** se rempliraient quand même, et personne ne les
relirait.

Deux choses ont changé.

1. **Le cabinet produit désormais quelque chose chez le client.** Depuis
   l'ADR 0158, un consultant entre chez un client par une session déléguée,
   revérifiée à chaque requête, et y établit des rapports signés. Ce rapport est
   le livrable de sa mission : le client le transmet à sa direction, à un
   auditeur, parfois à un donneur d'ordre.
2. **La décision des fondateurs, du 12 décembre 2026** : les rapports peuvent
   porter les couleurs du cabinet partenaire.

L'objection de l'ADR 0125 tombe donc précisément : la marque du cabinet a
désormais un endroit où s'afficher, et un seul — le rapport qu'il établit.

## Décision

**Un cabinet porte une marque — une couleur et un logo — qui s'imprime sur les
rapports établis par ses consultants en session déléguée, chez un client qui
l'a accepté pour cet accord, à côté de l'identité du client et jamais à sa
place.**

### La marque du cabinet

- Table `partner_firm_brands` (une ligne par cabinet, `V17`) : une couleur
  `#RRGGBB` et un logo (type, taille, empreinte SHA-256, octets).
- Le logo réutilise la règle du logo d'un client (`LogoPolicy` : type déclaré,
  octets magiques, 512 Kio), **restreinte à PNG et JPEG** : le moteur imprime
  le logo dans un PDF avec PDFBox, qui ne sait pas incruster du WebP sans une
  dépendance de plus. Accepter un WebP que le rapport ne saurait pas imprimer
  serait accepter une marque qui ne s'affiche nulle part — exactement ce que
  l'ADR 0125 refusait.
- La couleur doit se lire sur le blanc d'un rapport : contraste WCAG d'au moins
  4,5:1 (`ContrastGuard`), parce que le nom du cabinet s'écrit dans cette
  couleur.
- La base le redit : couleur en majuscules, logo PNG/JPEG, taille bornée, et
  les quatre colonnes du logo toutes présentes ou toutes absentes.
- Seul le **super-administrateur** l'édite, depuis la fiche du cabinet dans la
  console de l'éditeur. Il n'existe pas de rôle « administrateur de cabinet »
  dans QualitOS (ADR 0127 : un cabinet n'a pas d'administrateur ; ses
  consultants travaillent chez les clients avec le rôle que ceux-ci leur
  donnent).
- Un cabinet `PUBLISHER` (l'éditeur, ADR 0158) ne co-signe jamais : ses
  interventions sont du support, pas une mission.

### Le choix explicite du client

- Table `partner_engagement_cobrandings` (`V17`), une ligne par accord : le
  client a-t-il accepté, qui l'a décidé, quand. **Sans ligne, la réponse est
  non.** Rien ne s'imprime aux couleurs d'un tiers sans un geste de
  l'administrateur du client.
- Le choix est **par accord**, pas par cabinet : un client peut accepter la
  marque d'un cabinet pour une mission d'accompagnement à la certification et la
  refuser pour une autre.
- Une table à part, plutôt qu'une colonne sur `partner_engagements` : la
  décision a son propre auteur et sa propre date, et elle se reprend sans
  toucher à l'accord. Cloisonnée par client (RLS).
- Accepter sur un accord refusé ou repris est refusé (409) ; retirer reste
  toujours possible.

### Ce que le rapport reçoit

- Le moteur ne décide de rien : il demande à `api-core`
  (`GET /api/v1/delegation/report-branding`) en transmettant le jeton Keycloak
  et le jeton de délégation, **uniquement** quand son filtre de session
  déléguée a admis la requête.
- `api-core` revérifie la session et en tire **seul** le client, le cabinet et
  l'accord. Aucun identifiant ne vient de la requête : un consultant ne peut
  pas demander la marque d'un autre cabinet, ni celle de son cabinet chez un
  autre client.
- La marque n'est rendue que si l'accord est **accordé**, appartient à **ce**
  client et à **ce** cabinet, que le client a accepté, et que le cabinet est
  actif et n'est pas l'éditeur.
- **Échec fermé** : en session déléguée, si la marque n'a pas pu être lue, le
  rapport n'est pas produit (503). Un rapport sans la marque promise, mais
  signé et ancré, ne pourrait plus être corrigé.

### Ce que le rapport imprime

Sous le titre du rapport, à côté de ce qui y figurait déjà, un bandeau :
filet à la couleur du cabinet, logo, et la mention « Rapport établi par le
cabinet *X* pour le compte du client ». **Rien de ce que le rapport imprimait
n'est retiré.** Aujourd'hui, l'export PDF des tableaux de bord n'imprime pas
encore l'identité visuelle du client (il porte son identifiant et sa propre
charte) : le bandeau s'ajoute à ce contenu, il ne le remplace pas. Un logo
illisible est sauté, le reste du rapport est produit.

## Justification

- **Pourquoi en session déléguée seulement.** C'est le seul cas où le rapport
  est, de façon vérifiable, le travail du cabinet. Un rapport produit par le
  personnel du client aux couleurs d'un cabinet attribuerait au cabinet un
  travail qu'il n'a pas fait.
- **Pourquoi le consentement du client plutôt qu'une case du consultant.** Le
  rapport sort sous l'identité du client. Lui seul peut décider d'y associer un
  tiers ; le cabinet peut le demander, pas l'imposer.
- **Pourquoi l'échec fermé.** La marque fait partie du document signé. La
  sauter en silence produirait une pièce différente de celle que le client a
  acceptée, signée et ancrée — donc impossible à corriger.

## Conséquences

- ✅ Un cabinet signe visiblement son travail chez les clients qui l'acceptent ;
  le client garde la main, accord par accord, et peut reprendre son choix.
- ✅ Le cloisonnement tient par construction : cabinet, client et accord ne
  viennent que de la session revérifiée.
- ⚠ **Seul l'export PDF signé des tableaux de bord** porte la marque. Les autres
  rendus PDF du moteur (8D, dérogation, rapport de réclamation, rapport de NC
  fournisseur) et les factures d'`api-core` ne la portent pas encore. Le rapport
  de NC fournisseur vit dans un paquet plat (`SupplierNcReportRenderer`) : il se
  replie avant d'y être étendu (§18.3).
- ⚠ **L'interface ne sait pas encore ouvrir une session déléguée** (les écrans
  de l'ADR 0158 côté consultant ne posent pas l'en-tête de délégation) : le
  rapport co-signé ne s'obtient aujourd'hui que par l'API. La fiche du cabinet
  et le choix du client, eux, sont dans l'interface.
- ⚠ Pas de rôle d'administrateur de cabinet : un cabinet ne règle pas lui-même
  sa marque, il la fait régler par l'éditeur.
- ⚠ WebP refusé pour le logo d'un cabinet, alors qu'il est admis pour celui
  d'un client : la différence tient au rendu PDF, et se lève le jour où le
  moteur sait l'imprimer.
- ⚠ La migration est `V17`, après la `V16` de la branche du second facteur des
  consultants et auditeurs externes. Fusionnée avant elle, Flyway refuserait
  d'appliquer ensuite une `V16` plus ancienne que la version installée
  (comportement par défaut de Flyway, qu'`api-core` ne modifie pas) : l'ordre
  de fusion compte.

## Tests d'invariant

- Domaine (JUnit nu) : couleur lisible sur blanc, PNG/JPEG seulement, taille et
  octets magiques ; la marque n'est rendue que pour un accord accordé, du même
  client et du même cabinet, accepté, d'un cabinet actif non éditeur.
- Base réelle (Testcontainers, `PartnerBrandingOnPostgresTest`) : le même
  cabinet chez un autre client, un autre cabinet sous un accord accordé, ne
  reçoivent rien ; les contraintes refusent WebP, couleur en minuscules, logo
  incomplet et logo trop lourd.
- Moteur : hors session déléguée, `api-core` n'est pas appelé ; une marque
  illisible ne produit ni rapport, ni ancrage, ni trace d'audit ; le PDF garde
  son titre et l'identifiant du client.

## Références

- CLAUDE.md §10.3 (multi-tenancy), §16 (rôles), §18.2 #2 (client lu du jeton).
- ADR 0125 (identité du cabinet), ADR 0127 (messagerie du cabinet),
  ADR 0158 (session déléguée).
