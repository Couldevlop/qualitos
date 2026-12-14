# ADR 0162 — La licence compte les contributeurs ; les lecteurs sont illimités

- **Statut** : Accepté
- **Date** : 2026-12-14
- **Portée** : `api-core` (nouveau module `contributor`, `edition`, `user`),
  `libs/licensing` (documentation de `maxUsers`), `apps/web` (page Licence)
- **Modifie** : ADR 0082 (le plafond de la licence on-premise)
- **S'appuie sur** : ADR 0106 (cabinets partenaires), ADR 0158 (session déléguée),
  ADR 0159 (auditeurs externes)

## Contexte

Depuis l'ADR 0082, la licence on-premise plafonne les **membres actifs** d'un client,
quel que soit leur rôle. Un auditeur qui ne fait que lire prend donc une place comme un
responsable qualité. Cela pousse les clients à ne pas ouvrir de compte aux personnes qui
devraient consulter le système (direction, auditeurs, opérateurs qui lisent une
procédure), et cela ne dit rien des consultants des cabinets partenaires qui, eux,
écrivent chez le client par session déléguée sans être membres.

Décision du 14 décembre 2026 : la licence compte les **contributeurs** ; les lecteurs
sont gratuits et illimités.

## Décision

### 1. Un contributeur, deux origines

Les places prises chez un client sont la somme de :

**a) Ses membres contributeurs.** Un membre actif de l'annuaire (`app_users`) qui porte
au moins un rôle d'écriture : `admin_tenant`, `quality_director`, `quality_manager`,
`user`. Un membre dont tous les rôles sont `auditor` ou `external_auditor` (§16 :
« lecture seule étendue », « accès limité dans le temps, lecture preuves ») est un
**lecteur**. Un compte désactivé n'occupe rien. Un membre qui porte un rôle de lecture
ET un rôle d'écriture est un contributeur, compté une fois.

**b) Les consultants qui peuvent intervenir chez lui.** Une personne de cabinet compte
si elle peut ouvrir, **ce jour-là**, une session déléguée qui écrit (ADR 0158), c'est-à-dire
exactement les conditions de `PartnerAccessService.requireAccess(…, write = true)` :

- sa fiche (`partner_consultants`) est active ;
- son cabinet est actif et de genre `PARTNER` ;
- le client a accordé à ce cabinet un accord `GRANTED`, de portée `INTERVENE`, en
  vigueur ce jour (`starts_on` ≤ jour ≤ `ends_on`, bornes nulles ouvertes).

Chaque consultant compte une fois (`count(distinct)`).

Pourquoi ces choix, un par un :

- **L'accord porte sur le cabinet, pas sur la personne** (ADR 0106) : le client contracte
  avec un cabinet, qui change de consultant sans re-signature. Il n'existe donc aucune
  ligne « ce consultant chez ce client ». Ce qui donne le droit d'entrer, c'est être une
  personne active d'un cabinet sous accord : ce sont **toutes** ces personnes qui
  comptent, qu'elles aient déjà ouvert une session ou non. Compter les sessions ouvertes
  ferait dépendre la facture de l'usage d'hier, et laisserait un cabinet de vingt
  personnes n'occuper qu'une place.
- **Un accord `READ` ne compte pas** : sa session porte le rôle `auditor` et le filtre de
  délégation refuse toute écriture (ADR 0158 §5). C'est un lecteur, comme l'auditeur
  membre.
- **Une fiche sans compte rattaché compte** : la personne est inscrite par son cabinet et
  peut entrer dès sa première connexion, qui rattache la fiche (ADR 0106).
- **L'équipe de l'éditeur (`PUBLISHER`) ne compte pas** : elle entre pour paramétrer,
  reprendre des données ou assister (ADR 0158 §7) ; ce n'est pas un contributeur du
  client au sens commercial.

### 2. Où la place se vérifie

Une place se vérifie **seulement quand un changement en prend une de plus**, avant
toute écriture (le refus ne laisse rien derrière lui, comme à l'ADR 0082) :

| Geste | Vérifié |
| --- | --- |
| inviter ou créer un membre avec un rôle d'écriture | oui |
| donner un rôle d'écriture à un lecteur | oui |
| réactiver un contributeur | oui |
| inviter, créer ou réactiver un lecteur | **jamais** |
| passer d'un rôle d'écriture à un autre | non (la place était prise) |
| retirer un rôle d'écriture, désactiver | **jamais**, même au-delà du plafond |
| première connexion d'un contributeur inconnu de l'annuaire | oui (`LIMIT_REACHED`, membre non créé) |
| première connexion d'un lecteur | jamais |
| jeton qui donne un rôle d'écriture à un lecteur de l'annuaire | oui, sur l'état enregistré (`LIMIT_REACHED`, rien n'est recopié) |
| le client accorde un accord `INTERVENE` à un cabinet | oui, pour **toutes** les fiches actives du cabinet |
| le client accorde un accord `READ` | jamais |

Les autres chemins qui font grandir les consultants d'un client (inscrire ou réactiver
une fiche dans un cabinet, réactiver un cabinet) passent tous par `PartnerFirmService`,
appelé par le seul `PartnerFirmController`, qui est `@SaasOnly` : il répond 404 sur une
installation on-premise (ADR 0082). Or le plafond ne s'applique qu'on-premise ; en SaaS,
`MemberLimit` ne refuse rien. Ces chemins ne peuvent donc pas dépasser un plafond qui
existe, et ne sont pas vérifiés. Si la console des cabinets devait un jour exister
on-premise, ils devront appeler `ContributorSeats` pour chaque client sous accord
`INTERVENE` du cabinet.

Le refus reste celui de l'ADR 0082 : `EditionExceptions.MemberLimitReached`, **409**,
type `license-member-limit`. Le décompte comparé au plafond est membres contributeurs +
consultants.

La règle vit dans le module `contributor` (Clean Architecture, §18.3) : la classification
et le passage d'un état à l'autre dans l'agrégat `MemberSeat` (domaine), le décompte et
le refus dans `ContributorSeats` (application, ports `MemberCensus`, `ConsultantCensus`,
`SeatLimit`, horloge injectée), les requêtes en infrastructure. Le plafond de la licence
reste lu par `edition.MemberLimit`, branché comme `SeatLimit`.

### 3. Le champ de la licence garde son nom

`License.maxUsers` est **signé** dans les licences déjà émises : le renommer les
invaliderait. Il garde son nom et signifie désormais « contributeurs autorisés » ;
0 reste « sans limite ».

### 4. Ce que rend `GET /api/v1/edition`

Les champs existants gardent leur nom ; deux changent de sens ou de rôle :

| Champ | Sens |
| --- | --- |
| `maxUsers` | plafond de **contributeurs** (nom gardé, cf. §3) |
| `activeUsers` | inchangé : tous les membres actifs, lecteurs compris. Ce n'est plus ce que compare le plafond |
| `contributors` (nouveau) | places prises : `contributorMembers + contributorConsultants` |
| `contributorMembers` (nouveau) | membres contributeurs |
| `contributorConsultants` (nouveau) | consultants sous accord `INTERVENE` en vigueur |
| `readers` (nouveau) | membres actifs en lecture seule |

La page Licence montre « N contributeurs sur M », la répartition membres / consultants,
et « Lecteurs : illimités ».

## Limites connues (à arbitrer, non traitées ici)

1. **Le classement est par rôle, pas par droit.** api-core ne voit pas la matrice des
   droits que chaque client règle dans le moteur. Or, par défaut, `auditor` y reçoit
   déjà des gestes d'écriture : `nc.create`, `nc.photo`, `capa.verify`,
   `supplier.nc.declare` (et `external_auditor` : `document.acknowledge`). De plus,
   plusieurs routes du moteur (cycles PDCA, audits 5S, Ishikawa, constats d'audit,
   cercles) ne posent aucune garde de rôle au-delà de l'authentification. Un « lecteur »
   au sens de la licence peut donc écrire aujourd'hui. Fermer cet écart (retirer ces
   droits par défaut à l'auditeur, ou refuser toute écriture aux rôles de lecture dans le
   moteur, comme le fait la session `READ`) est une décision produit distincte.
2. **Un rôle donné directement dans Keycloak** à un lecteur, licence pleine, n'est pas
   recopié dans l'annuaire (le membre y reste lecteur et ne compte pas), mais le jeton,
   lui, porte le rôle : le moteur, qui lit le jeton, laisse écrire. Retirer le rôle dans
   Keycloak, ou refuser la connexion, n'est pas du ressort d'api-core.
3. **Décompte non verrouillé** : deux invitations simultanées peuvent dépasser le plafond
   d'une place, comme avant cette décision.

## Tests d'invariant

- `MemberSeatTest` (JUnit nu) : rôles d'écriture et de lecture, casse et anciens noms,
  compte désactivé, passages qui prennent ou non une place.
- `ContributorSeatsTest` (ports simulés) : usage séparé, refus comptant membres ET
  consultants, aucun refus pour lecteur / désactivation / changement de rôle d'écriture.
- `ContributorCensusRepositoryTest` (base H2) : comptes distincts, accord `READ`,
  cabinet suspendu, éditeur, accord échu, futur, proposé, repris, autre client.
- `EditionControllerWebTest` (`@WebMvcTest`) : forme JSON, absence de client, SaaS.
- `UserServiceTest`, `MemberProvisioningTest` : points de vérification du §2.
