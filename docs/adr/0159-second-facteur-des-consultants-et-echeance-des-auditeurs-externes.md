# ADR 0159 — Second facteur pour les consultants et les auditeurs externes, et échéance de l'accès d'un auditeur externe

- **Statut** : Accepté
- **Date** : 2026-12-12
- **Contexte de décision** : analyse administration et on-premise, points E4 et E5
- **Liens** : ADR 0158 (session déléguée), ADR 0059 (paliers d'authentification), CLAUDE.md §16 et §18.2 #5

## Contexte

Deux comptes ont des droits qui dépassent un seul client ou une seule période :

- **`consultant`** : un consultant de cabinet entre chez plusieurs clients, en
  session déléguée (ADR 0158). Un mot de passe volé ouvre tous ces clients à la fois.
- **`external_auditor`** : l'auditeur tiers (§16) lit les preuves et signe des
  attestations. La spécification promet un « accès limité dans le temps ».
  Aujourd'hui, rien ne le borne : le compte reste ouvert tant qu'un
  administrateur ne le ferme pas.

Le second facteur est déjà imposé à `super_admin` et `admin_tenant`, par un
sous-flux conditionnel au rôle dans le flux de connexion `browser-mfa-loa`
(`apply-step-up.sh`, `realm-export.json`).

## Décision

### 1. Le même sous-flux conditionnel pour `consultant` et `external_auditor`

Deux sous-flux s'ajoutent à côté des deux existants, avant le palier `gold` :

| Sous-flux | Condition | Exigence |
| --- | --- | --- |
| `…-otp-consultant` | rôle `consultant` | code à usage unique (TOTP) |
| `…-otp-external-auditor` | rôle `external_auditor` | code à usage unique (TOTP) |

Un compte de ces rôles sans TOTP enrôlé est conduit à l'enrôler à sa connexion
suivante, comme l'administrateur aujourd'hui.

**Le script ne se contentait pas du nom du flux.** `apply-step-up.sh` sortait
dès que le realm était sur `browser-mfa-loa`. Sur une préproduction ou une
production déjà basculée, ajouter un sous-flux au script n'aurait rien changé.
Le contrôle porte désormais sur la **présence de chacun des sous-flux attendus** ;
s'il en manque un, le flux est reconstruit (même procédure qu'aujourd'hui).

### 2. L'échéance de l'auditeur externe est une revendication du jeton

- L'administrateur du client saisit la **date de fin** quand il invite un
  auditeur externe, ou quand il donne ce rôle à un membre. Elle est obligatoire
  pour ce rôle, et ne peut pas être passée.
- `api-core` calcule l'instant de fin : **le lendemain de la date de fin, à
  00:00 UTC**. L'accès vaut donc toute la journée indiquée. Le calcul est fait à
  un seul endroit.
- L'instant est écrit dans l'attribut de compte Keycloak `qualitos_access_until`.
  L'attribut est déclaré dans le profil utilisateur, **lisible et modifiable par
  l'administration seule** : un auditeur ne peut pas prolonger son propre accès.
- Un mappeur du client web le publie dans le jeton sous `access_until`, comme
  `tenant_id`.
- **Les deux services** (`api-core` et le moteur) refusent en `403` tout jeton
  qui porte le rôle `external_auditor` sans `access_until`, ou dont
  `access_until` est passé. La vérification est sans état, comme celle du client.

Pourquoi pas une tâche planifiée qui désactiverait le compte à l'échéance :
`api-core` n'a pas d'ordonnanceur, et `app_users` est sous RLS : une tâche qui
parcourt tous les clients demanderait de contourner l'isolation. Le moteur, qui
sert l'essentiel des lectures, n'a pas la table des membres. Une revendication du
jeton est vérifiée par les deux services sans rien lire.

La date est aussi gardée dans `app_users.access_until`, pour l'afficher dans
l'écran de l'équipe.

### 3. Échec fermé, et ce que cela impose au déploiement

Un jeton `external_auditor` sans `access_until` est refusé. Conséquences :

- le mappeur et l'attribut doivent être posés sur le realm **avant** de déployer
  les services : `apply-step-up.sh` les pose, et il est déjà appelé par
  `deploy.sh` (Kubernetes) et `qualitos-compose.sh` (mode léger) ;
- **les auditeurs externes qui existent déjà perdent l'accès** jusqu'à ce que
  l'administrateur leur fixe une date de fin (écran de l'équipe, modification du
  membre).

## Conséquences

- Un consultant et un auditeur externe ne se connectent plus sans second facteur.
- L'accès d'un auditeur externe se ferme de lui-même à la date fixée, sur les
  deux services. Un jeton émis avant l'échéance cesse de servir à l'échéance,
  sans attendre son expiration.
- Le rôle `external_auditor` ne peut plus être donné sans date de fin.

## Ce qui n'est pas livré

- **Palier `gold` pour une session déléguée en écriture** (analyse E4) : il
  dépend du code de la session déléguée (ADR 0158), qui n'est pas encore sur la
  branche principale. À faire après sa fusion.
- **Refus à la connexion** : un auditeur externe échu se connecte encore à
  Keycloak ; c'est chaque appel aux API qui est refusé. L'écran ne traduit pas
  encore ce `403` en message (« votre accès a pris fin »).
- **Ordre de fusion** : la migration `V16` d'api-core suppose `V15` (ADR 0158)
  déjà appliquée ; Flyway refuse une migration plus ancienne que la dernière
  appliquée. La branche de la session déléguée se fusionne d'abord.
- **Vérification sur un Keycloak réel** : l'enrôlement TOTP d'un consultant, le
  refus d'un auditeur échu et la reconstruction du flux sur un realm déjà basculé
  n'ont pas été exercés sur une instance. Ils sont à recetter en préproduction.

## Tests d'invariant

- `ExternalAccessDeadlineTest` (JUnit nu, dans chaque service) : date
  obligatoire pour le rôle, date passée refusée, fin le lendemain à 00:00 UTC,
  jeton sans échéance ou échu refusé, autres rôles non concernés.
- `ExternalAccessDeadlineFilterTest` (chaque service) : refus `403` en
  `problem+json`, passage des autres jetons.
- `UserServiceTest` : la date est exigée, écrite chez le fournisseur d'identité et
  en base, et effacée quand le rôle est retiré.
