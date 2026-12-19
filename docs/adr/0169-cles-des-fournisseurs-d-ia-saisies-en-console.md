# ADR 0169 — Les clés des fournisseurs d'IA se saisissent en console, et c'est le moteur qui les transmet

- **Statut** : Proposé
- **Date** : 2026-12-19
- **Portée** : `apps/api-quality-engine` — module `airouting` (`domain/`,
  `application/`, `infrastructure/`, `web/`), `AiGatewayClient`, migration
  `V201__ai_provider_keys.sql` ; `apps/ai-service` — `presentation/security.py`,
  `presentation/container.py`, routes qui appellent un modèle,
  `domain/model/provider_credentials.py` ; `apps/web` — `/admin/ia` et
  `/platform/ia` ; `infra/` — secret `qualitos-api-quality-engine-ai-keys`
- **S'appuie sur** : ADR 0102 (fournisseur épinglé par client, sans repli),
  ADR 0048 (fournisseur choisi par l'environnement), ADR 0021 et 0014 (jeton de
  service vers l'ai-service), ADR 0086 (RLS), ADR 0017 (garde-fous LLM04)

## Contexte

Les clés d'API de Mistral et d'Anthropic ne se réglaient que par les variables
d'environnement de l'ai-service (`MISTRAL_API_KEY`, `ANTHROPIC_API_KEY`) : une
seule clé par fournisseur pour toute la plateforme, posée au déploiement.

Décision des fondateurs : ces clés se saisissent dans les consoles, à deux niveaux.

- **Clé de plateforme**, saisie par le super-administrateur : une par fournisseur
  externe.
- **Clé du client** (« apportez votre clé »), saisie par l'administrateur du
  client : quand elle existe, elle remplace la clé de plateforme pour ce client.

Exigences posées : chiffrement au repos avec le mécanisme existant, clé jamais
réaffichée (ni réponse ni journal), second facteur et journal d'audit sans la
valeur pour l'écriture et le retrait, client tiré du jeton, variables
d'environnement gardées comme repli, aucun repli entre fournisseurs. Le modèle
local (Ollama) n'a pas de clé et ne change pas.

## Décision

### 1. Le moteur résout la clé et la transmet à chaque appel, sur le canal de service

Deux voies étaient ouvertes : le moteur résout la clé et la joint à l'appel, ou
l'ai-service la résout lui-même. **Le moteur la résout.**

- Le moteur détient déjà la politique d'IA du client (ADR 0102), la table des
  clés et le contexte du client issu du jeton. L'ai-service n'a ni base
  transactionnelle ni RLS : le faire lire la table l'obligerait à recevoir une
  connexion à la base des clients et la clé maître, c'est-à-dire un second
  détenteur du secret à protéger, pour une table qu'il ne doit pas voir.
- Le secret n'a ainsi qu'**un** propriétaire : le moteur le chiffre, le stocke,
  le déchiffre le temps de l'appel. L'ai-service ne le garde pas : la clé reçue
  ne vit que le temps de la requête, sur une copie de l'adaptateur.

**Transport.** La clé voyage en **en-tête**, jamais dans le corps :
`X-Provider-Key-Mistral`, `X-Provider-Key-Anthropic`. Le nom de l'en-tête lie la
clé à son fournisseur : une clé Mistral ne peut pas servir à appeler Anthropic,
même si le fournisseur qui répond diffère de celui que le moteur attendait.

**Canal de service seulement.** L'ai-service n'accepte ces en-têtes que d'un
appelant dont le jeton est celui d'un **client de service** (`azp` présent dans
`TRUSTED_SERVICE_AZP`, ou son équivalent `X-Dev-Claims` en développement). Un
jeton de personne qui les porte reçoit 403, et rien n'est appelé : sans cette
règle, n'importe quel utilisateur pourrait faire payer sa clé ou faire passer
ses demandes sous un compte choisi. Une clé mal formée reçoit 400 sans être
citée ; le motif refuse aussi les caractères de contrôle (pas d'injection
d'en-tête).

**Quelles clés partent.**

| Politique du client | En-têtes joints |
| --- | --- |
| Épinglé sur Mistral ou Anthropic | La seule clé effective de ce fournisseur |
| Épinglé sur le modèle local | Aucun |
| Non épinglé (défaut de la plateforme) | La clé effective de **chaque** fournisseur externe |

Le cas « non épinglé » joint les deux clés parce que le moteur ne sait pas, sans
appel supplémentaire, quel fournisseur l'ai-service retient par défaut. Chaque
clé restant liée à son fournisseur par le nom de son en-tête, l'ai-service
n'utilise que celle du fournisseur qui répond ; joindre l'autre ne la livre à
personne. Les calculs purs (SPC, anomalies, prévisions…) ne portent aucune clé.

**Clé effective** = clé du client, sinon clé de plateforme en base, sinon rien —
et l'ai-service applique alors sa variable d'environnement. Les variables
d'environnement restent donc le repli de la plateforme, sans changement pour une
installation qui ne saisit rien.

**Aucun repli entre fournisseurs** (ADR 0102) : la clé suit le fournisseur
épinglé, jamais l'inverse. Une clé enregistrée mais illisible (chiffre altéré,
clé maître absente ou changée) fait **échouer** l'appel ; elle ne retombe pas sur
la clé de plateforme ni sur l'environnement, qui ne sont pas le compte que le
client a choisi.

**Fournisseur configuré.** Un fournisseur doté d'une clé effective en base
compte comme configuré dans `/admin/ia`, même si l'ai-service n'a pas de
variable d'environnement pour lui : sinon l'épinglage le refuserait (422) alors
que ses appels aboutiraient.

### 2. Chiffrement : une instance dédiée du mécanisme existant

Le moteur a déjà `itsm.SecretCipher` (AES-256-GCM, nonce aléatoire de 96 bits,
clé dérivée par SHA-256), qui chiffre les secrets des connecteurs. Il est
réutilisé, **dans une instance distincte**, avec sa propre clé maître :
`QUALITOS_AI_KEYS_SECRET_KEY` (propriété `qualitos.ai.provider-keys.secret-key`),
**sans valeur par défaut**.

- Absente, ou de moins de 32 caractères : le coffre est fermé. Rien ne
  s'enregistre (503 `ai-key-vault-unavailable`), et l'écran le dit. Une clé
  d'API n'est jamais stockée en clair, ni sous une clé maître connue de tous.
- La clé maître est créée **une fois** par `deploy.sh` (secret
  `qualitos-api-quality-engine-ai-keys`, monté sur le moteur en préproduction,
  production et installation chez le client) et par `qualitos-compose.sh` en mode
  léger (gardée dans le `.env`). Régénérée, elle rendrait illisibles les clés
  déjà saisies : les appels de ces clients échoueraient (point 1).

Le bean existant des connecteurs n'a pas été réutilisé tel quel : il a sa propre
clé maître (`QUALITOS_ITSM_CRYPTO_KEY`, ADR 0170), et une clé par usage évite que
la fuite ou la rotation de l'une atteigne les secrets chiffrés par l'autre.

### 3. Stockage : une table, une portée explicite

Table `ai_provider_keys` (V201) : `scope` (`PLATFORM` | `TENANT`), `tenant_id`,
`provider` (`anthropic` | `mistral` seulement), `key_cipher`, `key_last4`,
`updated_at`, `updated_by`.

- **Pourquoi une portée explicite.** La politique RLS de la plateforme (ADR 0086)
  rend visible à toute session une ligne dont `tenant_id` est NULL : c'est ce qui
  permet à chaque client de lire la clé de plateforme pour s'en servir en repli.
  Mais « NULL » seul ne dit pas si la ligne est une clé de plateforme ou une clé
  de client mal écrite. La colonne `scope` le dit, une contrainte lie
  `PLATFORM` ⇔ `tenant_id IS NULL`, et deux index uniques partiels garantissent
  une clé de plateforme par fournisseur et une clé par client et par fournisseur.
  Toutes les requêtes nomment la portée.
- **Limite assumée.** La même politique RLS laisse une session de client
  **écrire** une ligne sans client. Ce n'est donc pas la base qui protège la clé
  de plateforme contre un client : c'est le code, où aucune requête faite au nom
  d'un client ne vise la portée `PLATFORM`, et où l'écriture de cette portée
  n'est exposée que sous `/api/v1/platform/**` (rôle `SUPER_ADMIN`). Le test
  `AiProviderKeysOnPostgresTest` le montre explicitement.
- **NLQ.** Le compte en lecture seule du NLQ reçoit par défaut `SELECT` sur
  toute table neuve ; la V201 le lui retire sur `ai_provider_keys`.

### 4. Droits, second facteur, journal

| Surface | Adresse | Droit |
| --- | --- | --- |
| Clé du client | `GET`, `PUT /{fournisseur}`, `DELETE /{fournisseur}` sur `/api/v1/ai/provider-keys` | `authz.manage` (administrateur du client) ; client tiré du jeton, jamais de l'adresse ni du corps |
| Clé de plateforme | mêmes verbes sur `/api/v1/platform/ai/provider-keys` | `SUPER_ADMIN` (règle d'URL et `@PreAuthorize`) |

- Écrire ou retirer une clé exige le **second facteur** (`StepUpGuard`, 403
  `step-up-required` sinon).
- Chaque écriture ou retrait est **journalisé** (`ai.provider-key.stored`,
  `.replaced`, `.removed`, ressource `ai-provider-key`) avec la portée, le
  fournisseur et les quatre derniers caractères — jamais la clé. Une clé de
  client s'inscrit au journal du client ; une clé de plateforme, au journal du
  compte de l'éditeur qui l'a posée.
- Les réponses ne rendent que `configured`, les quatre derniers caractères, la
  date et l'auteur. Les `toString` des objets qui portent une clé la masquent.

## Conséquences

- Un client peut faire passer ses demandes sous son propre compte chez Mistral ou
  Anthropic sans intervention de l'éditeur, et la plateforme peut changer sa clé
  sans redéploiement.
- Une installation sans clé maître continue de fonctionner sur les variables
  d'environnement ; seule la saisie en console est fermée.
- Le second facteur fait perdre la saisie : après la réauthentification, la clé
  se saisit de nouveau. Elle n'est gardée nulle part dans le navigateur.

## Limites et points ouverts

- **Bouton « tester la clé ».** Non livré. L'écran de messagerie a un envoi
  d'essai comparable ; un essai de clé exigerait un appel réel au fournisseur,
  facturé, et une route dédiée dans l'ai-service. À arbitrer.
- **Journal de plateforme.** La piste d'audit de la plateforme
  (`/api/v1/platform-audit`) vit dans api-core ; la clé de plateforme se
  journalise dans le moteur, au journal du compte de l'éditeur.
- **Rotation de la clé maître.** Non prévue : la changer exige de ressaisir les
  clés.

## Références

- CLAUDE.md §18.2 #2, #3, #4, #5 ; §18.3
- ADR 0014, 0021, 0048, 0086, 0102
