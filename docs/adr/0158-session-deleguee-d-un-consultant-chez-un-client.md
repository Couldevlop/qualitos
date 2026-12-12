# ADR 0158 — La session déléguée : un consultant entre chez un client sur un jeton signé par api-core, revérifié à chaque requête

- **Statut** : accepté
- **Date** : 2026-12-11
- **Portée** : `api-core` (nouveau module `delegation`, ajout d'un genre de
  cabinet `PUBLISHER`, migration `V15`), `api-quality-engine` (nouveau module
  `delegation`, propagation vers `api-core`), `apps/web` (portefeuille du
  consultant, accès des cabinets côté client, coquille métier).
- **Complète** : l'ADR 0106 (cabinets partenaires), qui laissait « l'entrée
  effective d'un consultant dans l'espace d'un client » à un ADR dédié.
- **Corrige** : le commentaire de `EngagementScope`, qui disait le consultant
  « utilisateur ordinaire du client », en contradiction avec l'ADR 0106 §7.

## Contexte

L'ADR 0106 a posé le consentement : l'éditeur propose, l'administrateur du client
accorde un accès daté (`READ` ou `INTERVENE`) et le reprend quand il veut. Mais le
jeton d'un consultant ne porte pas de `tenant_id` (ADR 0106 §7), et tout l'accès
aux données passe par le `tenant_id` du jeton (`CLAUDE.md` §18.2 #2). Aucun
consultant ne pouvait donc entrer chez un client. `PartnerAccessService.requireAccess`
n'avait aucun appelant, et `partner.access.used` n'était qu'une ligne de journal
technique.

Notre propre équipe était dans le même cas : pour paramétrer un client ou reprendre
ses données, la seule voie était un compte ordinaire chez lui, indiscernable d'un
salarié et sans terme. C'est exactement ce que l'ADR 0106 voulait abandonner.

Trois exigences cadrent la décision :

1. le client reste désigné par un jeton **signé et validé**, jamais par le corps
   d'une requête ;
2. le client peut reprendre l'accès **à tout instant**, et la reprise vaut pour la
   requête suivante ;
3. chaque action faite dans la session est **journalisée dans la piste d'audit du
   client**, avec l'acteur réel (la personne et son cabinet).

## Options examinées

### A. Échange de jeton Keycloak (RFC 8693)

Keycloak émettrait, sur demande, un jeton portant le `tenant_id` du client.

**Écartée.** Keycloak 25, notre version, ne propose l'échange de jeton qu'en
fonctionnalité *preview*, et il ignore les accords : ils vivent dans la base
d'`api-core`. Pour décider, il lui faudrait un SPI maison qui interroge
`api-core` à chaque échange. Ce serait une seconde implémentation de la règle
d'accès, dans un composant que nos bancs ne savent pas exercer. Et la révocation
ne serait pas immédiate : un jeton émis resterait valable jusqu'à son terme.

### B. Un compte « ombre » créé dans le client et lié à l'accord

**Écartée.** C'est l'état antérieur sous un autre nom. Le consultant redevient un
membre du client, il entre dans son annuaire, et sa sortie dépend d'un ménage à
faire.

### C. Un jeton de délégation signé par api-core, présenté *à côté* du jeton Keycloak — **retenue**

## Décision

### 1. Deux jetons, deux rôles distincts

Une requête faite en session déléguée porte **deux** jetons :

- `Authorization: Bearer <jeton Keycloak>` : **qui** agit. C'est le jeton ordinaire
  du consultant, avec son second facteur et son rafraîchissement habituel. Rien ne
  change dans la chaîne Keycloak.
- `X-Qualitos-Delegation: <jeton de délégation>` : **chez qui** il agit. Ce jeton
  est émis par `api-core`, signé HS256, et porte `sub` (le compte du consultant),
  `tenant_id`, `sid` (l'identifiant de la session, aussi en `jti`), `scope`
  (`READ` ou `INTERVENE`), `iat` et `exp`.

Un jeton de délégation seul ne sert à rien : son `sub` doit être celui du jeton
Keycloak validé de la même requête, sinon il est refusé. Un jeton de délégation
volé sans la session Keycloak de son titulaire n'ouvre donc rien.

Le `tenant_id` vient ainsi d'un jeton signé, validé par le serveur et lié à
l'identité authentifiée, ce qui respecte §18.2 #2. Le corps et les paramètres de
la requête ne le portent jamais. Pour ouvrir une session, le consultant désigne
un **accord** (`POST /partner/portfolio/{engagementId}/sessions`), et c'est
l'accord, relu en base, qui fixe le client.

### 2. La clé de signature dérive de `QUALITOS_SECRET_KEY`

La clé HS256 est `HMAC-SHA256(QUALITOS_SECRET_KEY, "qualitos/delegation/v1")`.
Seul `api-core` signe et vérifie : le moteur ne détient pas la clé (point 4).
Aucun secret nouveau n'est donc à distribuer, et toutes les répliques d'`api-core`
partagent la même clé sans table ni coordination.

**Sans `QUALITOS_SECRET_KEY`, la délégation est refusée** (`503`). Elle ne
retombe pas sur une clé par défaut. C'est le même parti que le coffre des
messageries (ADR 0127). Faire tourner `QUALITOS_SECRET_KEY` ferme les sessions en
cours, qui durent huit heures au plus : c'est acceptable.

### 3. Une session est une ligne, et la ligne fait foi

Table `delegated_sessions` (migration `V15`, sous la politique RLS des tables
d'un client, ADR 0086) : client, accord, cabinet, genre de cabinet, consultant,
compte, noms figés à l'ouverture, portée, `opened_at`, `expires_at`, `ended_at`,
`ended_by`, `end_reason` (`CLOSED_BY_DELEGATE` ou `REVOKED_BY_CUSTOMER`).

- **Durée.** Une session dure au plus **8 heures**, et jamais au-delà du dernier
  jour de l'accord. `expires_at = min(ouverture + 8 h, lendemain de ends_on à 0 h)`.
- **Fin.** Le consultant la ferme ; l'administrateur du client la **reprend**.
  Reprendre l'accord lui-même (ADR 0106) ferme aussi toutes ses sessions, sans
  écrire dans leurs lignes : la revérification du point 4 échoue dès la requête
  suivante.
- **Invariants sur l'agrégat** (`DelegatedSession`) : une session terminée ne se
  rouvre pas, ne se termine pas deux fois, et seul son titulaire la ferme. Une
  session d'un autre client se répond « introuvable » et non « interdit » (même
  raison qu'à l'ADR 0106).

### 4. Revérifier à chaque requête, sans cache

À **chaque** requête portant un jeton de délégation, `api-core` rejoue :

1. la signature, l'échéance et l'identité du `sub` avec le jeton Keycloak ;
2. la session : elle existe, n'est pas terminée et n'est pas échue ;
3. `PartnerAccessService.requireAccess` : cabinet actif, consultant actif, accord
   `GRANTED` et en vigueur ce jour. L'accord trouvé doit être **celui** de la
   session : un accord repris puis ré-accordé ne ressuscite pas les sessions de
   l'ancien.
4. la portée : une requête qui écrit sous un accord `READ` est refusée.

Le moteur, dont la base est distincte, ne lit pas `delegated_sessions`. À chaque
requête déléguée, il appelle `GET /api/v1/delegation/introspect` sur `api-core`
en propageant les deux jetons. Il n'y a **pas de cache**, donc la reprise vaut
pour la requête suivante. Si `api-core` ne répond pas, le moteur répond `503` et
ne laisse rien passer.

`requireAccess` a donc deux appelants réels : l'ouverture d'une session et chaque
introspection.

### 5. Les droits d'une session : un rôle fixe par portée, jamais d'administration

`consultant` n'est pas un rôle métier (`SystemRole`), et `@RequiresPermission`
refuserait tout. Le serveur substitue donc aux autorités du jeton Keycloak un rôle
fixe :

| Portée de l'accord | Rôle métier de la session | Pourquoi |
| --- | --- | --- |
| `READ` | `auditor` | « lecture seule étendue » (§16) |
| `INTERVENE` | `quality_manager` | pilote les cycles et les actions, n'administre pas |

À ce rôle s'ajoute la marque `ROLE_DELEGATED_SESSION`. Les rôles d'administration
(`admin_tenant`, `super_admin`) ne sont **jamais** attribués. De plus :

- **une session `READ` n'écrit rien.** Toute méthode autre que `GET`, `HEAD` ou
  `OPTIONS` est refusée par le filtre, quels que soient les droits du rôle ;
- **les surfaces qui permettraient d'étendre son propre accès sont fermées**,
  quelle que soit la portée. Côté moteur : matrice des droits (`/authz`), clés
  d'API, webhooks, modules du client, surface plateforme. Côté `api-core`, la
  session n'ouvre que la **lecture de l'annuaire** (`GET /api/v1/directory/**`)
  et l'introspection. Tout le reste est refusé en `403`, y compris
  `/partner-access`, les comptes, les rôles, la messagerie et la facturation ;
- **un jeton qui porte déjà un `tenant_id`** (un membre du client) ne peut pas
  présenter de jeton de délégation : la requête est refusée plutôt que de
  choisir l'un des deux clients ;
- **les fermetures sont posées dans la chaîne d'autorisation de Spring**
  (`denyAll` sur un comparateur réservé aux requêtes déléguées), qui voit le même
  chemin que celui que route le `DispatcherServlet`. Le filtre en est la seconde
  barrière, et il refuse en plus toute requête déléguée dont le chemin brut n'est
  pas canonique (`%`, `;`, `//`, `\`, segment `.` ou `..`) au lieu de la
  normaliser : comparer des préfixes sur une URI brute se contourne par
  encodage.

La correspondance portée → rôle est **à valider par le produit** : un cabinet en
intervention a les droits d'un manager qualité du client tels que ce client les a
réglés dans sa matrice.

### 6. La piste d'audit du client nomme l'acteur réel

Chaque requête faite en session déléguée sur le moteur écrit un événement dans
`audit_events`, la piste chaînée du client que son administrateur lit (ADR 0109
pour la plateforme, §11.5 pour le client). Cela vaut pour les lectures comme pour
les écritures, et pour les requêtes refusées comme pour les autres. L'événement
est écrit **après** la requête et **dans sa propre transaction** : une écriture
annulée laisse quand même sa trace.

| Champ | Valeur |
| --- | --- |
| `actor_type` | `EXTERNAL` |
| `actor_user_id` | le compte du consultant (`sub`) |
| `action` | `delegation.read`, `delegation.write` ou `delegation.refused` |
| `resource_type` / `resource_id` | `delegated_session` / l'identifiant de la session |
| `summary` | « GET /api/v1/nc → 200 : Jeanne Martin (Cabinet Alpha) pour le compte du client, session en lecture » |
| `payload_json` | cabinet, genre de cabinet, accord, portée, méthode, chemin, statut |

Les noms sont **figés à l'ouverture** dans la session et recopiés dans
l'événement : l'annuaire du client ne connaît pas le consultant, et un nom
recalculé plus tard pourrait ne plus dire qui a agi ce jour-là.

`audit_events` ne gagne **aucune colonne**. Ajouter des colonnes aurait obligé à
changer l'empreinte (`AuditEventHasher`) et le déclencheur d'ajout seul (V157),
au risque de faire échouer la vérification des événements déjà écrits.

L'ouverture, la fermeture et la reprise d'une session sont consignées dans la
piste de la plateforme (`PARTNER_SESSION_OPENED`, `_CLOSED`, `_REVOKED`).
L'administrateur du client les lit dans l'écran des accès des cabinets, qui liste
les sessions, ouvertes ou non, avec leur titulaire, leur terme et qui y a mis fin.

**Limite connue.** Les lectures de l'annuaire faites directement sur `api-core`
pendant une session (sélecteur de personne) sont journalisées en `partner.access.used`
dans les journaux techniques, pas dans `audit_events`. Les actions métier qui en
découlent, elles, passent par le moteur et y sont tracées.

### 7. Le support de l'éditeur passe par le même chemin

Un cabinet porte désormais un **genre** : `PARTNER` (par défaut) ou `PUBLISHER`.
Le genre `PUBLISHER` désigne l'équipe de l'éditeur (paramétrage, reprise de
données, assistance), et un seul cabinet peut le porter (index unique partiel).
Notre personnel suit donc le même parcours qu'un cabinet : l'éditeur propose,
**le client accorde** pour une durée, chaque requête est revérifiée et
journalisée, et le client reprend l'accès quand il veut. L'écran du client
affiche « Support de l'éditeur » au lieu d'un nom de cabinet.

Aucun compte ordinaire n'est créé chez le client, et `super_admin` reste hors des
écrans métier : un membre du support utilise un compte `consultant` rattaché au
cabinet `PUBLISHER`.

## Conséquences

- Un consultant entre chez un client sans y devenir membre. Il est visible comme
  tiers, nominativement, à chaque requête.
- La reprise par le client vaut pour la requête suivante, sur les deux services.
- Chaque requête déléguée sur le moteur coûte un aller-retour vers `api-core`.
  Les consultants sont peu nombreux, et le surcoût ne touche pas les membres du
  client.
- `MemberProvisioningFilter` (ADR 0093) n'inscrit jamais un consultant dans
  l'annuaire du client, puisque son jeton Keycloak ne porte pas de `tenant_id`.

### Ce qui n'est pas livré par cette décision

- **On-premise** : la console de l'éditeur, où l'on déclare les cabinets, est
  `@SaasOnly` (ADR 0082). Une installation sur site ne peut donc déclarer ni
  cabinet ni support de l'éditeur. Le proxy du mode léger ne route pas non plus
  `/api/v1/partner*`, et `QUALITOS_SECRET_KEY` n'y est pas fournie.
- **Accès de secours** (*break-glass*) à deux personnes, notifié au client
  (analyse E2) : non traité.
- **Notification du client** à l'ouverture et à la fin d'une session (E6), et
  **séparation des tâches** entre rédaction et validation par un même délégué
  (E7) : non traitées.
- **Écrans** : le bandeau « vous agissez chez … », l'ouverture d'une session
  depuis le portefeuille du consultant et la liste des sessions avec la reprise
  dans l'écran des accès du client ne sont pas livrés avec cette décision. Les
  routes existent ; les écrans restent à faire.
- **Envoi d'une dérogation au client** depuis une session déléguée : le moteur
  propage le jeton de délégation vers `api-core`, mais `api-core` n'ouvre en
  session déléguée que la lecture de l'annuaire. L'envoi (`POST /api/v1/mail`)
  y est refusé.
- **Second facteur** imposé aux consultants et palier renforcé pour une session
  en écriture (E4) : objet d'un ADR distinct.

## Alternatives écartées (détail)

- **Remplacer le jeton Keycloak par le jeton de délégation** (un seul `Bearer`,
  décodeur à deux émetteurs). Cette option fait perdre la preuve du second
  facteur et le rafraîchissement Keycloak. Elle oblige aussi à remplacer le
  `JwtDecoder` auto-configuré des deux services, et donc à reprendre tous les
  bancs qui le simulent.
- **Vérifier la signature dans le moteur, avec une clé asymétrique publiée en
  JWKS.** La revérification du point 4 impose de toute façon un appel à
  `api-core` à chaque requête. Une vérification locale n'ajouterait rien, sauf
  une clé de plus à distribuer.
- **Un cache de l'introspection.** Il ferait durer une reprise jusqu'à son
  expiration, alors que c'est précisément la garantie promise au client.

## Tests d'invariant

- `DelegatedSessionTest` (JUnit nu) : la durée est bornée par 8 h et par l'accord,
  une session terminée ne se rouvre pas, seul son titulaire la ferme, et le client
  ne reprend que les siennes.
- `DelegationServiceTest` (ports simulés) : ouverture, introspection refusée pour
  chacune des conditions, et accord ré-accordé qui ne ressuscite pas une session.
- `HmacDelegationTokenAdapterTest` : signature, falsification, échéance, absence
  de clé.
- `DelegationWebTest` (`@WebMvcTest`) et `DelegatedRequestFilterTest` côté
  `api-core` ; `DelegationDomainTest`, `DelegatedRequestServiceTest`,
  `DelegationInfrastructureTest` et `DelegatedSessionFilterWebTest` côté moteur :
  lecture seule, surfaces fermées, jamais de rôle d'administration, échec fermé
  si `api-core` ne répond pas, audit écrit après la requête, y compris en cas
  d'échec.
- `DelegatedSessionConstraintsOnPostgresTest` (`@Tag("migration")`) : la base
  refuse une fin sans motif, une échéance antérieure à l'ouverture et deux
  cabinets `PUBLISHER`.

## Références

- `CLAUDE.md` §16, §18.2 #2, #5, §18.3
- ADR 0082, 0086, 0093, 0106, 0109, 0125, 0127
- `docs/specs/2026-11-05-console-super-admin.md`
