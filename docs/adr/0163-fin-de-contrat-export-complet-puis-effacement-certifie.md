# ADR 0163 — Fin de contrat : export complet, puis effacement certifié

- **Statut** : Accepté
- **Date** : 2026-12-15
- **Portée** : `libs/tenant-footprint` (nouvelle bibliothèque), `api-core` (module
  `offboarding`, V19), `api-quality-engine` (module `offboarding`, V192),
  `api-iot-hub` (module `offboarding`), `ai-service` (`DELETE /v1/ai/rag/collection`),
  `apps/web` (console de l'éditeur, page « Fin de contrat »), `infra/k8s/qualitos`
  (URL du hub IoT pour api-core)
- **S'appuie sur** : ADR 0048 (jeton de service vers ai-service), ADR 0086 (isolation
  des clients en base), ADR 0094 (GED, objets compressés), ADR 0109 (journal de la
  plateforme en ajout seul)
- **Traite** : risque R-07 du registre SMSI (`docs/smsi/03-registre-risques.md`)

## Contexte

Jusqu'ici, la fin du contrat d'un client se limitait à `TenantService.deactivate`, un
drapeau : rien n'était exporté, rien n'était effacé (R-07, contrôle 8.10 « Absent »).
Les données d'un client sont réparties dans trois bases (api-core, moteur qualité, hub
IoT), le stockage objet (`tenants/{id}/…`), les comptes Keycloak et une collection
vectorielle dans Qdrant. La piste d'audit du moteur (`audit_events`,
`audit_event_counters`, `anchor_receipts`) est protégée contre toute suppression par
des déclencheurs (V62, V157).

Décisions du fondateur reprises ici : un export unique et lisible sans QualitOS, puis un
effacement, pas avant trente jours, confirmé par second facteur et par la saisie du nom
du client, et un certificat d'effacement signé et ancré. Les factures, le journal de la
plateforme et les sauvegardes en cours de rotation survivent, et le certificat le dit.

## Décision

### 1. Une empreinte du client découverte, pas listée

`libs/tenant-footprint` lit le catalogue PostgreSQL (tables et clés étrangères) et en
déduit l'empreinte d'un client : les tables à colonne `tenant_id`, les colonnes
propriétaires déclarées (`standards.owner_tenant_id` au moteur), puis, de proche en
proche, les tables enfants atteintes par clé étrangère. Elle calcule l'ordre
d'effacement (enfants d'abord), rompt les cycles sur une clé nullable et sait
« conserver » une table (exportée, pas effacée). Une table ajoutée demain avec un
`tenant_id` entre donc dans l'export et l'effacement sans que personne ait à y penser.

Elle refuse de planifier quand une clé `ON DELETE CASCADE / SET NULL / SET DEFAULT`
part d'une table qui n'est pas effacée vers une table effacée, et contrôle à
l'exécution, avant chaque suppression, qu'aucune ligne d'un autre client ne serait
touchée par une cascade entre tables effacées. Elle ne lit que les clés internes au
schéma `public`.

### 2. Étape 1 : l'export, après gel du client

`POST /api/v1/offboarding/tenants/{tenantId}/export` (api-core, `SUPER_ADMIN`, second
facteur) :

1. **gèle le client** : `TenantService.deactivate`, puis chaque compte de `app_users`
   est désactivé dans Keycloak et ses sessions fermées. Sans ce gel, les utilisateurs
   pourraient écrire pendant les trente jours d'attente, et ces écritures seraient
   effacées sans avoir été remises ;
2. envoie au moteur la part qui ne vit pas chez lui, en ZIP : les tables d'api-core
   (`db/api-core/…`), la fiche `tenants`, le logo (`logo/…`), et la part du hub IoT
   (`db/iot-hub/…`) ;
3. le moteur construit l'archive en tâche de fond (l'ingress coupe à 60 s) : une
   entrée JSON par table, chaque objet de `tenants/{id}/` sous `files/` (décompressé
   s'il était gzip), un `manifest.json` (SHA-256 de chaque entrée), sa signature
   hybride Ed25519 + ML-DSA-65 avec les clés publiques (`manifest.sig.json`) et un
   `LISEZMOI.txt`. La piste d'audit du moteur y figure. L'archive est déposée dans
   `offboarding/{id}/` et se télécharge par lien temporaire (15 min).

La console relève l'état par `POST …/sync`. Les actes sont inscrits au journal de la
plateforme : `TENANT_EXPORT_REQUESTED`, `TENANT_EXPORTED`.

### 3. Étape 2 : l'effacement, pas avant trente jours

`POST …/purge` avec `{tenantName}`. L'agrégat `Offboarding` (api-core) porte les
invariants : effacement seulement après un export abouti, pas avant
`exportedAt + 30 jours` (horloge injectée), nom du client saisi à l'identique, quatre
étapes enregistrées chacune une fois, certificat seulement quand les quatre sont faites.
Le second facteur est exigé par api-core et, à nouveau, par le moteur.

1. **Moteur qualité** (tâche de fond reprenable) : en une transaction, les lignes de
   l'empreinte puis la piste d'audit par `audit_guard.erase_tenant_audit_trail`
   (§4) ; puis les objets `tenants/{id}/` et les archives `offboarding/{id}/`,
   rejoués à chaque reprise et vérifiés vides ; puis la collection Qdrant, par
   ai-service, dont la route n'accepte que le jeton de service (ADR 0048) et vérifie
   l'absence de la collection après suppression.
2. **Hub IoT** : lignes de l'empreinte en une transaction, puis rafraîchissement de
   l'agrégat continu `iot_telemetry_hourly` s'il existe.
3. **Comptes Keycloak** : suppression de chaque compte de `app_users`, un refus du
   fournisseur fait échouer l'étape (la suppression existante, qui taisait ses
   échecs, n'est pas utilisée).
4. **api-core** : lignes de l'empreinte, **sauf** `invoices`, `invoice_lines` et
   `billing_profiles`, et la fiche `tenants`, conservée désactivée.

Chaque étape faite est enregistrée aussitôt : un effacement interrompu reprend là où il
s'est arrêté. C'est pourquoi le contrôleur n'est pas `@Transactional` sur cette route,
par exception à §18.3 règle 5.

### 4. La piste d'audit levée pour un client, et inscrite

V192 ajoute `audit_guard.erase_tenant_audit_trail(tenant, acteur)`, `SECURITY DEFINER`.
Elle inscrit la levée dans `audit_guard.audit_trail_erasures` (client, transaction,
acteur, date, nombres de lignes), puis efface les trois tables pour ce client. Les
déclencheurs de V157/V62 sont redéfinis pour ne laisser passer une suppression que si
une telle inscription existe **dans la transaction courante** et pour ce client. La
fonction refuse tout client qui n'a pas, au registre `tenant_offboarding_jobs`, un
export abouti depuis trente jours et un effacement en cours. En dehors d'elle, la
protection est inchangée.

### 5. Le certificat

Rendu en PDF par api-core (PDFBox) quand les quatre étapes sont faites. Il énonce :
l'identité du client, la date et les empreintes de l'export, les dates de
l'effacement, les lignes effacées par table et par service, la piste d'audit effacée,
les fichiers et archives supprimés, les comptes supprimés, la collection vectorielle
supprimée, ce qui subsiste et pourquoi, et la date après laquelle aucune sauvegarde
ne contient plus le client. Son SHA-256 est signé en hybride et ancré par le moteur
(`POST /api/v1/platform/offboarding/{id}/certificate-seal`, second facteur), sur la
chaîne de la plateforme (client nul) pour que l'ancrage ne recrée pas de ligne au nom
du client effacé. PDF, empreinte, signature et référence d'ancrage sont conservés dans
`tenant_offboardings` (V19), table nommée `target_tenant_id` pour rester hors de
l'empreinte qu'elle prouve. `TENANT_PURGE_STARTED` et `TENANT_PURGED` sont inscrits au
journal de la plateforme.

### 6. Ce qui subsiste

- Factures, lignes, profil de facturation et fiche `tenants` : conservation légale
  des pièces comptables.
- Le journal de la plateforme (ADR 0109), en ajout seul, qui porte l'export et
  l'effacement.
- Le registre des travaux au moteur et l'inscription de la levée de la piste.
- Le registre d'ancrage Hyperledger Fabric, s'il est activé : identifiant du client
  et empreintes.
- Les sauvegardes quotidiennes des bases (`infra/k8s/deps/60-backup.yaml`, 2 h,
  rotation `find -mtime +14`) : un dossier n'est retiré qu'au passage qui suit ses
  quinze jours révolus ; le certificat donne donc la fin de l'effacement plus seize
  jours. Sur la plateforme hébergée, aucune copie hors serveur n'est configurée.

### 7. Le délai de 90 s, pour ces routes seulement

Décision du fondateur : pour un gros client, le lancement de l'export (part
d'api-core et du hub IoT transmise au moteur) et l'effacement (hub IoT, comptes,
base d'api-core) peuvent durer jusqu'à 90 s, au-delà de la minute par défaut de
l'ingress. Le délai global n'est pas touché :

- la fin de contrat est servie sous `/api/v1/offboarding/tenants/{tenantId}`,
  hors de `/api/v1/tenants`, pour qu'un ingress dédié
  (`templates/ingress-offboarding.yaml`, préfixe simple, sans motif à joker) porte
  `proxy-read-timeout` et `proxy-send-timeout` à 90 s ; le chart est commun à la
  préproduction, à la production et au déploiement sur site ;
- les appels d'api-core au moteur et au hub IoT s'arrêtent à 75 s (connexion
  5 s), pour qu'api-core enregistre l'échec et réponde avant que le proxy ne
  coupe ;
- l'installation sur site par docker compose passe par un proxy dont le délai
  global est déjà de 300 s : la route y est seulement nommée vers api-core ;
- l'appel du moteur à ai-service a lieu dans le travail de fond du moteur, hors
  de la requête du navigateur : son délai n'est pas concerné ;
- la console n'a pas de délai HTTP propre.

L'effacement enchaîne plusieurs appels bornés chacun à 75 s ; si leur somme
dépasse 90 s, le proxy coupe la réponse, mais les étapes faites restent
enregistrées et un nouvel appel reprend où l'effacement s'est arrêté.

## Limites connues (à arbitrer, non traitées ici)

- La désactivation d'un client reste un drapeau qui ne bloque ni la connexion ni les
  écritures ; le gel tient à la désactivation des comptes Keycloak. Les jetons
  d'accès déjà émis restent valides jusqu'à leur échéance.
- Les comptes des cabinets partenaires ne sont pas des comptes du client : leurs
  engagements auprès de lui sont effacés, leurs comptes restent.
- Le contrôle du second facteur est repris dans api-core (`JwtSecondFactor`) avec les
  mêmes clés de configuration que `StepUpAuthentication` du moteur, faute de
  bibliothèque partagée.
- La fonction d'effacement de la piste est exécutable par le rôle applicatif du
  moteur ; elle se borne elle-même par le registre des travaux (§4).
- Les clés étrangères qui traversent deux schémas ne sont pas lues par la
  bibliothèque d'empreinte.
- La borne de seize jours vaut pour la sauvegarde du chart Kubernetes. Une
  installation sur site garde ses vidages quatorze jours par `backup.sh` (même
  règle), mais peut activer la copie hors serveur (`backup-offsite`, profil
  « hors-site »), qui emporte aussi les pièces jointes : le certificat ne connaît
  pas la durée de cette copie.
- Le stockage objet (MinIO) et l'index vectoriel ne sont pas dans les sauvegardes
  quotidiennes des bases (R-05) ; le certificat ne parle donc que des bases.

## Tests d'invariant

- `FootprintPlannerTest`, `FootprintOnPostgresTest` : ordre, cycles, conservation,
  refus des cascades vers des lignes hors du client, contrôle à l'exécution.
- Moteur, api-core, hub IoT : domaine en JUnit nu, service avec ports simulés,
  contrôleurs en `@WebMvcTest` (403 hors `SUPER_ADMIN`, 403 sans second facteur),
  intégration Testcontainers sur le schéma complet (deux clients, l'autre intact,
  piste levée inscrite, protection intacte hors de la fonction).
- ai-service : la route de suppression refuse un jeton d'utilisateur (403) et
  n'efface rien.
