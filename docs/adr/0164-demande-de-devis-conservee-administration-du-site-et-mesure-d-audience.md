# ADR 0164 — Demande de devis conservée, administration du site et mesure d'audience

- **Statut** : Proposé
- **Date** : 2026-12-15
- **Portée** : `apps/site` (page `devis.html`, `devis.js`, `audience.js`),
  `apps/site-contact` (paquets `devis` et `admin`, `base.py`, outil `outils/compte_admin.py`),
  `infra/k8s/site` (`site.yaml`, `audience-et-donnees.yaml`, `deploy.sh`),
  `.github/workflows/ci.yml` (job « Formulaire de contact »)
- **S'appuie sur** : ADR 0118 (protections du formulaire de contact : jeton daté, débits)

## Contexte

Décisions des fondateurs :

- chaque bouton « Demander un devis » ouvre un **questionnaire détaillé** qui permet à
  l'équipe de préparer une proposition chiffrée **sans démonstration préalable** ; le
  formulaire court « Demander une démonstration » reste tel quel ;
- les demandes sont **conservées** et consultées sur une **page d'administration du
  site**, pas dans la console QualitOS ;
- cette page exige un **second facteur TOTP obligatoire** et doit être fortement protégée ;
- l'audience du site (visites par pays, par jour, par mois) est mesurée par **Umami
  auto-hébergé**.

Jusqu'ici, `site-contact` ne stockait rien : il recevait une demande, envoyait un
courriel et l'oubliait. Conserver des demandes de prospects crée un traitement de
données personnelles et une surface authentifiée sur un service public.

## Décision

### 1. Le questionnaire de devis

Une page dédiée, `devis.html`, plutôt qu'une section de la page d'accueil : le
questionnaire compte une trentaine de questions, que la page d'accueil (une seule page,
menu qui suit le défilement) porterait mal ; une adresse propre permet aussi de
présélectionner l'offre (`devis.html?offre=<clé>`, mêmes clés que les panneaux
`offres-<clé>`) et fonctionne sans script pour y arriver.

Les listes de choix reprennent **ce que le site affiche déjà** : les cinq offres, les
secteurs du formulaire de démonstration, les normes de la section « Normes », les trois modes de
déploiement. La question des familles de modules souhaitées a été retirée par décision
des fondateurs. Le service les applique en **listes
blanches** (`apps/site-contact/app/devis/domaine.py`) ; une valeur hors liste est refusée
en nommant le champ. Les champs conditionnels (certifications si certifié, échéance si
une certification est visée, détail de reprise si reprise) sont exigés ou ignorés côté
serveur selon la réponse qui les ouvre, quoi que la page ait masqué.

La route `POST /api/contact/devis` reprend, dans le même ordre, les protections de la
demande de démonstration (ADR 0118) : débit par adresse, taille, piège à robots, jeton
daté, validation, plafond du service. Puis elle **enregistre** la demande et envoie un
courriel de synthèse à `contact@qualitos.fr`, groupé par section, `Reply-To` sur le
demandeur, par le même relais SMTP. Base en panne : le courriel part quand même ; relais
en panne : la demande reste en base. Seul l'échec des deux est rendu au visiteur, avec
l'adresse à laquelle écrire. Aucune donnée du demandeur n'est journalisée.

L'**issue du courriel d'alerte** est notée sur la demande, après l'envoi : « envoyée »
avec sa date, ou « en échec » avec sa date et une raison courte (120 caractères au plus)
qui n'est que le nom de l'erreur et, s'il y en a un, le code de réponse SMTP — jamais le
texte du relais, qui peut citer le compte ou l'hôte. L'envoi réussi donne une ligne de
journal de niveau info portant le seul identifiant de la demande ; avec la configuration
de journalisation actuelle d'uvicorn, les lignes de niveau info des journaux
`site-contact` ne sont pas émises (seuls les avertissements et les erreurs le sont) :
c'est la base, et non le journal, qui fait foi. Si la base tombe entre
l'enregistrement et cette note, l'issue reste « inconnue », l'échec est journalisé, et
le visiteur reçoit la même réponse. Les demandes reçues avant ce suivi n'ont pas d'issue
connue : elles sont affichées « inconnue ». Motif : le 19 décembre 2026, un redémarrage
du service a effacé le journal où seul l'échec aurait figuré, et il n'était plus possible
de savoir si l'alerte d'un devis était partie.

### 2. Les données des prospects (RGPD)

| Point | Décision |
| --- | --- |
| Finalité | Préparer une proposition chiffrée et recontacter le demandeur à son sujet. |
| Base légale | Mesures précontractuelles prises à la demande de la personne (RGPD art. 6.1.b) ; la case d'accord du formulaire recueille en plus son accord explicite pour être recontactée. |
| Données | Celles du questionnaire : identité et coordonnées professionnelles, description de l'organisation et du besoin. Aucune donnée sensible n'est demandée. |
| Lieu | Base PostgreSQL du namespace `qualitos-site`, sur le nœud de l'hébergeur ; boîte `contact@qualitos.fr` pour le courriel. |
| Accès | Le seul compte d'administration du site (§3). Aucun accès depuis la plateforme QualitOS. |
| Durée de conservation | **À fixer par le responsable du traitement.** Elle est réglable (`DEVIS_CONSERVATION_JOURS`, en jours) ; tant qu'elle n'est pas fixée, rien n'est effacé et le service le signale au démarrage. Une fois fixée, les demandes plus anciennes sont effacées à chaque nouvelle demande. Aucune valeur n'est proposée ici. |

### 3. La page d'administration

Servie par `site-contact` sous `/api/contact/admin`, jamais liée depuis le site public,
`noindex` (en-tête et balise). HTML rendu au serveur **sans aucun script ni style en
ligne** : la politique de contenu y est `default-src 'none'; style-src 'self'`.

- **Connexion** : identifiant, mot de passe et code TOTP (RFC 6238, `pyotp`) dans **un
  seul envoi**, vérifiés tous les trois à chaque tentative ; le refus ne dit pas lequel
  était faux. Un formulaire en deux temps apprendrait à l'attaquant que le mot de passe
  est le bon. Aucune session n'existe après le mot de passe seul.
- **Mot de passe** : seule son empreinte Argon2id est stockée, dans le secret
  `site-admin`, avec l'identifiant et le secret TOTP (160 bits au moins). Le titulaire
  les produit lui-même avec `apps/site-contact/outils/compte_admin.py`, qui ne montre le
  secret TOTP qu'une fois (adresse `otpauth://`, QR si le paquet `qrcode` est présent) et
  crée le secret par l'entrée standard de `kubectl`. Les vérifications Argon2 sont
  sérialisées : chacune réserve la mémoire de son paramétrage, dans un service de 256 Mio.
- **Code TOTP** : fenêtre de ±1 pas ; un code n'est accepté que pour un pas
  **strictement postérieur** au dernier utilisé, mémorisé en base et consommé de façon
  atomique : un code ne sert qu'une fois. Un code juste accompagné d'un mauvais mot de
  passe n'est pas consommé.
- **Verrou** : 5 échecs en 15 minutes depuis un même réseau (/24, /48), ou 20 échecs en
  une heure pour le compte, et les tentatives sont refusées **sans être vérifiées**
  jusqu'à la fin de la fenêtre. Aucun verrou définitif : sur un compte unique, ce serait
  un moyen gratuit d'en priver son titulaire. Les échecs sont en base et survivent à un
  redémarrage. L'ingress borne en plus le débit à 30 requêtes par minute et par adresse.
- **Session** : côté serveur, en mémoire du processus (un seul exemplaire, ADR 0118) ;
  identifiant **renouvelé** à la connexion ; 15 minutes d'inactivité, 4 heures au plus
  (réglables) ; la déconnexion la détruit côté serveur. Cookie `__Host-`, `Secure`,
  `HttpOnly`, `SameSite=Strict`. Un redémarrage déconnecte.
- **CSRF** : jeton de session dans chaque formulaire qui modifie (connexion, suivi,
  déconnexion), comparé en temps constant.
- **Réponses** : `Cache-Control: no-store`, `X-Frame-Options: DENY`, `X-Robots-Tag`,
  `Referrer-Policy: no-referrer`. Messages d'erreur génériques.
- **Journal** : chaque tentative de connexion (acceptée, refusée, verrouillée), chaque
  déconnexion, modification de suivi et export, avec l'instant et le **réseau** d'origine
  (adresse tronquée), jamais le contenu d'une demande. Consultable sur la page.
- **Fonctions** : liste (plus récentes d'abord, filtres statut, offre, dates), fiche
  complète, issue du courriel d'alerte (colonne de la liste et ligne de la fiche ; une
  alerte en échec marque toute la ligne et s'écrit en toutes lettres, la couleur ne
  faisant que le souligner), statut (nouveau, en cours, proforma envoyée, clos) et note interne, export
  CSV (`;`, UTF-8 avec BOM) dont toute cellule commençant par `=`, `+`, `-`, `@`,
  tabulation ou retour chariot est préfixée d'une apostrophe (injection de formule),
  lien vers le tableau de bord d'audience.

Sans base ou sans compte configurés, ces routes **n'existent pas** et le formulaire de
démonstration fonctionne comme avant.

### 4. La mesure d'audience : Umami

Umami 3.5.1, image officielle `ghcr.io/umami-software/umami`, épinglée par étiquette et
empreinte, télémétrie coupée. Il ne dépose pas de cookie et ne conserve pas l'adresse IP ;
le script lui demande en plus de respecter « Do Not Track » et de ne compter que
`qualitos.fr`.

Le script (`/script.js`) et la collecte (`/api/send`) sont servis **par qualitos.fr**, sur
deux chemins exacts routés vers Umami : la politique de contenu du site reste
`script-src 'self'; connect-src 'self'`, sans aucune origine tierce. L'identifiant du site
dans Umami n'existe qu'après sa déclaration : il est publié par une ConfigMap facultative
(`site-audience`) sous `/audience/identifiant`, lu par `audience.js` ; absent, rien n'est
chargé.

Le tableau de bord est sur **stats.qualitos.openlabconsulting.com**, nom d'hôte distinct de qualitos.fr (la zone de qualitos.fr n'est pas administrable, celle d'openlabconsulting.com l'est chez Cloudflare) : l'image officielle ne se sert pas sous
un sous-chemin (`BASE_PATH` est fixé à la construction de l'image). Les visites par pays,
par jour et par mois se lisent sur la page du site dans ce tableau de bord, en choisissant
la période.

### 5. La base

Une instance PostgreSQL 17 dans `qualitos-site`, **deux bases et deux comptes** :
`site_contact` et `umami`, chacun propriétaire de la sienne, `CONNECT` retiré à `PUBLIC`.
Mots de passe dans le secret `site-postgres`, jamais dans le dépôt. Les tables de
`site_contact` sont créées par le service au premier accès ; une colonne ajoutée après
coup l'est par un `ALTER TABLE … ADD COLUMN IF NOT EXISTS` du même schéma
(`apps/site-contact/app/base.py`), pour qu'une table déjà en production la reçoive.

## Conséquences

- Le titulaire du compte crée les secrets `site-postgres`, `site-umami`, `site-admin` et,
  après la déclaration du site dans Umami, la ConfigMap `site-audience`
  (`docs/runbooks/site-qualitos-fr.md`, §9). `deploy.sh` n'applique la base et Umami
  qu'une fois leurs secrets présents.
- Un enregistrement DNS `stats.qualitos.openlabconsulting.com` (zone Cloudflare d'openlabconsulting.com) est nécessaire au tableau de bord.
- Au premier accès au tableau de bord, le compte par défaut d'Umami doit être changé
  aussitôt : il est connu de tous.
- La durée de conservation des demandes reste **à décider** (§2).
- La sauvegarde de cette base n'est pas encore organisée.

## Tests d'invariant

`apps/site-contact/tests/` : chaque liste blanche, chaque borne, chaque champ exigé ou
conditionnel ; enregistrement et relecture sur un vrai PostgreSQL (job CI) ; contenu du
courriel ; issue de l'alerte notée (envoi réussi, échec sans le texte du relais, base
tombée avant la note, table antérieure mise à niveau et demandes héritées « inconnues »)
et affichée dans la liste et la fiche ; connexion acceptée, mot de passe seul refusé, code faux, code rejoué, verrou
et levée du verrou, expiration de session, rotation de l'identifiant, déconnexion côté
serveur, refus CSRF, accès sans session, échappement d'une saisie hostile, export CSV
neutralisé, débit. Couverture exigée : 98 %.

## Références

- RFC 6238 (TOTP), RFC 4226 §4 (longueur du secret), RFC 9106 (Argon2)
- RGPD art. 5.1.e (limitation de la conservation), art. 6.1.b (mesures précontractuelles)
- Umami 3.5.1 : `Dockerfile`, `src/lib/csp.ts`, `src/tracker/index.ts`, `docker/proxy.ts`
