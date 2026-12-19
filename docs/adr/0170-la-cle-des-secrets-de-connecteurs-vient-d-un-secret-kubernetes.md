# ADR 0170 — La clé des secrets de connecteurs vient d'un secret Kubernetes, sans valeur par défaut

- **Statut** : Proposé
- **Date** : 2026-12-19
- **Portée** : `apps/api-quality-engine` — `itsm/SecretCipher`,
  `itsm/ConnectorVaultUnavailableException`, `itsm/ItsmExceptionHandler`, services
  des connecteurs ITSM, ERP, EHR et de messagerie ; `infra/k8s/deploy.sh`, valeurs
  du chart (préprod, prod, sur site) ; mode léger (`qualitos-compose.sh`,
  `docker-compose.yml`)
- **S'appuie sur** : ADR 0007 (SPI des connecteurs), ADR 0169 (clé maître des clés
  de fournisseur d'IA, même mécanisme)

## Contexte

`SecretCipher` chiffre en AES-256-GCM les secrets des connecteurs
(`itsm_connections.credential_cipher`, `comm_connections.webhook_url_cipher`,
`erp_connections.credential_cipher`, `ehr_connections.credential_cipher` ; V16,
V82, V83, V84). Sa clé venait de `qualitos.itsm.crypto.key`, avec une phrase de
passe écrite dans le dépôt comme valeur par défaut. Aucun fichier d'infrastructure
ne posait cette propriété : en préprod, la clé effective était donc la phrase du
dépôt, et un secret chiffré sous une clé publique n'est pas chiffré (§18.2 #3).

Constat en préprod, base `qualitos_quality` : aucune ligne dans les quatre tables.
Aucun secret n'est à rechiffrer.

## Décision

1. **Aucune valeur par défaut.** La propriété est liée à la variable
   `QUALITOS_ITSM_CRYPTO_KEY`. Absente ou de moins de 32 caractères, le moteur
   démarre, journalise un avertissement (sans la valeur), et tout chiffrement ou
   déchiffrement lève `ConnectorVaultUnavailableException`.
2. **503, pas 500.** `ItsmExceptionHandler` (portée globale) répond
   `503 connector-vault-unavailable` avec un message qui nomme la variable. Une
   synchronisation ou un test de connexion sans clé remonte ce 503 au lieu d'un
   rapport d'échec : la connexion n'est pas pénalisée, ni désactivée à force
   d'échecs. La notification de messagerie, non bloquante par contrat, s'arrête
   sans exception ni pénalité.
3. **La clé vient d'un secret Kubernetes.** `deploy.sh` crée, pour toutes les
   éditions, `qualitos-api-quality-engine-connectors` (32 octets aléatoires en
   base64) par `ensure_secret` : créé une fois, jamais régénéré. Le moteur le lit
   par `extraSecretRefs` (préprod, prod, sur site). En mode léger,
   `qualitos-compose.sh` garde la variable dans le `.env`, et le compose la
   transmet.
4. La signature de `SecretCipher` (constructeur à une chaîne, `init()`) est gardée :
   l'ADR 0169 en crée une instance avec sa propre clé maître.

## Conséquences

- **Pas de rotation.** Aucun mécanisme ne rechiffre les secrets sous une clé neuve.
- **Changer la clé oblige à ressaisir les secrets des connecteurs** : ceux qui
  sont enregistrés ne se déchiffrent plus (503). C'est pourquoi le secret n'est
  jamais régénéré par `deploy.sh`, et pourquoi la variable du mode léger se
  sauvegarde avec le `.env`.
- Une installation sans la variable (poste de développement, par exemple) voit ses
  connecteurs répondre 503 ; le reste du moteur fonctionne.
- Le paquet `itsm` reste plat (dette §18.3) : cette décision n'y touche que le
  strict nécessaire.

## Vérification

- `SecretCipherTest` : sans clé, clé vide, clé de 31 caractères, clé de 32
  caractères, aller-retour, chiffré d'une autre clé en échec.
- Tests des services ITSM, ERP, EHR et messagerie : clé absente propagée sans
  compter d'échec ; notification arrêtée sans pénalité.
- `ItsmControllerTest`, `CommControllerTest` : 503 et type
  `connector-vault-unavailable`.
- `QualityEngineContextLoadsTest` : le contexte démarre avec la clé de test tirée au
  hasard par `application-test.yml`.

## Références

CLAUDE.md §11, §18.2 #3 ; ADR 0007, ADR 0169.
