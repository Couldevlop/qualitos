# ADR 0167 — Recherche web à sens unique pour la rédaction de procédures

- **Statut** : Proposé
- **Date** : 2026-12-18
- **Portée** : `apps/ai-service` (route `POST /v1/ai/websearch/procedure`,
  `domain/model/websearch.py`, `domain/service/web_result_sanitizer.py`,
  `application/usecase/procedure_web_search.py`, `infrastructure/websearch/`),
  `infra/k8s/deps/35-searxng.yaml`, `infra/k8s/qualitos` (`networkpolicy.yaml`,
  `networkpolicy-searxng.yaml`, `values.yaml`, `values-preprod.yaml`),
  `infra/searxng/settings.yml`, `docker-compose.dev.yml`
- **S'appuie sur** : ADR 0014 et 0021 (jeton de service de la passerelle IA),
  ADR 0046 et 0049 (RAG par client), ADR 0102 (fournisseur épinglé par client,
  échec fermé)

## Contexte

Décision des fondateurs : la fenêtre « Nouvelle procédure » (section « Analyses IA »)
fait rédiger par l'IA une procédure documentée, et l'IA « se basera principalement sur
la GED déjà existante, les référentiels cochés et le web ». La GED et les normes
adoptées sont des données du client ; le web est une source extérieure.

Interroger le web depuis une plateforme qui détient des données de clients ouvre deux
risques symétriques :

1. **Fuite sortante** : une requête construite à partir du contexte saisi, du nom de
   l'organisation, d'un extrait de la GED ou d'une réponse de modèle qui les a lus
   enverrait ces données à un moteur de recherche tiers, et à ses journaux.
2. **Contenu entrant hostile** : une page de résultats est écrite par n'importe qui.
   Ouverte automatiquement, elle fait de la plateforme un client HTTP pilotable de
   l'extérieur (SSRF, OWASP A10) ; recopiée telle quelle dans un prompt, elle devient
   une injection de consignes (OWASP LLM01).

## Décision

### 1. Un métamoteur auto-hébergé, appelé par l'ai-service seul

SearXNG est déployé à côté de l'ai-service (`infra/k8s/deps/35-searxng.yaml`, et le
profil `websearch` de `docker-compose.dev.yml`). L'image est **épinglée par empreinte**
(`searxng/searxng:2026.12.16-8394d4f5b@sha256:dd79ab04…`) : un tag se déplace, une
empreinte non. Instance interne : pas d'ingress, pas de port publié, format `json`
activé, limiteur et proxy d'images désactivés, liste de moteurs restreinte à des
moteurs web généralistes. La clé secrète vient du Secret `qualitos-searxng`
(`SEARXNG_SECRET`), jamais versionnée ; sans elle SearXNG ne démarre pas.

Seul l'ai-service l'interroge (`SEARXNG_URL`), derrière la passerelle : le moteur de
qualité appelle `POST /v1/ai/websearch/procedure` avec son jeton de service, comme
pour toute fonction d'IA. Sans `SEARXNG_URL`, ou si SearXNG ne répond pas, la route
rend **503** et l'appelant rédige sans source web ; aucun moteur public ne prend le
relais.

### 2. Des requêtes construites uniquement à partir des listes fermées

La route n'accepte que des **codes** : catégorie, sous-catégorie (qui doit appartenir
à la catégorie), secteur, type, référentiels — les listes de la fenêtre. Tout autre
champ, tout code inconnu, tout texte libre est refusé en **422** avant qu'aucune
requête ne parte. La requête est fabriquée, de façon déterministe, à partir des
**libellés** de ces listes (`procédure <sous-catégorie> <catégorie> <référentiels>
<secteur>`). « Autre (à préciser dans le contexte) » et « Tous secteurs » n'y ajoutent
rien ; le type est validé mais n'y entre pas, un mot isolé comme « Support »
n'apportant rien à un moteur généraliste.

Si un référentiel est coché, une **seconde requête, courte**, part aussi : le libellé
du premier référentiel coché, seul (« ISO 9001 »). Mesuré le 2026-12-19 depuis le pod
de l'ai-service en préprod : « procédure Maîtrise documentaire Qualité ISO 9001 » rend
0 résultat, « ISO 9001 » rend `fr.wikipedia.org/wiki/ISO_9001`, « ISO 9001 ISO 14001 »
et « ISO 9001 ISO 14001 ISO 45001 » rendent 0 : la requête courte ne porte donc qu'un
référentiel. D'un libellé double, elle ne garde que la première désignation :
« AS9100 / EN 9100 » a fait répondre le moteur Wikipédia en erreur HTTP à deux
reprises, et SearXNG suspend alors ce moteur pour les recherches suivantes ;
« AS9100 » (0 résultat) et « ISO 22000 » (`fr.wikipedia.org/wiki/ISO_22000`) non. Les résultats des deux requêtes sont alternés, la requête complète
d'abord, pour que l'une ne chasse pas l'autre sous le plafond ; l'assainissement
dédoublonne ensuite par adresse et applique le plafond. Une requête en échec n'empêche
pas l'autre de servir ; si toutes échouent, la route rend 503. Sans référentiel, une
seule requête part.

N'entrent **jamais** dans une requête : l'organisation, le contexte saisi, un texte de
la GED, une norme adoptée par le client, ni une sortie de modèle qui aurait vu l'une de
ces données. Le modèle n'écrit pas de requête. La requête ne dit donc rien d'un client
que la liste des procédures types ne dise déjà.

### 3. Des résultats tenus pour non fiables

- Seuls `title`, `url` et `content` de la réponse JSON de SearXNG sont lus ; le reste
  (images, cadres, infoboîtes) est ignoré.
- **Aucune page de résultat n'est ouverte** ; les redirections de SearXNG ne sont pas
  suivies.
- Assainissement : balises et blocs `script`/`style` retirés (avant et après
  dés-échappement des entités), caractères de contrôle et de format supprimés, espaces
  réduits, titre borné à 200 caractères, extrait à 500 ; une adresse qui n'est pas
  `http`/`https` absolue écarte son résultat ; dédoublonnage par adresse ; huit
  résultats au plus.
- Ni les requêtes ni les résultats ne sont journalisés : seuls le client, le nombre de
  requêtes, d'échecs et de résultats retenus le sont.
- L'appelant place les résultats dans le prompt **entre des délimiteurs**, présentés
  comme des données à ne jamais suivre comme des consignes.
- Les sources retenues sont **montrées à l'utilisateur** avec la procédure rédigée
  (CLAUDE.md §22 #13) : il voit d'où vient ce que l'IA propose.

### 4. Réseau

Le chart exclut SearXNG des autorisations générales du namespace, puis :

- en **entrée**, seul le pod `ai-service` atteint SearXNG, sur son port ;
- en **sortie**, SearXNG n'atteint que le DNS du cluster (`kube-system`, port 53) et le
  web public en TCP 80/443, à l'exception des plages privées, partagées et lien-local
  (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `169.254.0.0/16`,
  `100.64.0.0/10`) — ni le réseau interne, ni l'adresse de métadonnées d'un hébergeur.

L'ai-service n'a pas de politique de sortie dans le chart : rien n'y bloque l'appel à
SearXNG.

## Alternatives écartées

- **API de recherche commerciale** (clé d'API d'un moteur) : chaque requête part chez
  un tiers lié par contrat à un compte de la plateforme, avec ses journaux et sa
  juridiction ; SearXNG agrège sans compte et se déploie dans le périmètre.
- **Requêtes écrites par le modèle** : le modèle a lu le contexte et la GED ; ce qu'il
  écrit peut les recopier. Seules des valeurs de liste fermée garantissent que rien du
  client ne sort.
- **Ouvrir les pages de résultats** pour en extraire plus de texte : SSRF, contenu
  arbitraire et volumineux dans le prompt, et un robot de la plateforme qui visite des
  adresses choisies par des tiers. Le titre et l'extrait suffisent à citer une source.
- **Pas de web du tout** : contraire à la décision des fondateurs ; la recherche reste
  un complément, son absence n'empêche pas la rédaction.

## Conséquences

- ✅ Aucune donnée d'un client ne quitte la plateforme par la recherche web.
- ✅ Les sources web sont citées et vérifiables par l'utilisateur.
- ✅ SearXNG en panne ou non déployé dégrade la rédaction (sans source web), sans
  l'empêcher.
- ⚠ Une requête bâtie sur des libellés génériques ramène des résultats génériques :
  c'est le prix de l'étanchéité.
- ⚠ Les réglages SearXNG existent en deux exemplaires (`infra/searxng/settings.yml`
  pour docker-compose, ConfigMap de `35-searxng.yaml`) : toute modification se reporte
  aux deux.
- SearXNG ne lit son réglage qu'au démarrage. `deploy.sh` pose dans le modèle de pod
  l'empreinte SHA-256 de la ConfigMap (annotation `checksum/settings`) : un réglage
  modifié change le modèle de pod, et Kubernetes remplace le pod au déploiement suivant.
  Constaté en préprod le 2026-12-19 : après la PR #428, la ConfigMap était à jour mais
  le pod tournait sur l'ancien réglage, jusqu'à un redémarrage à la main.
- ⚠ Monter de version SearXNG = relever la nouvelle empreinte et la reporter dans les
  deux fichiers.
- ⚠ Une installation sur site sans accès à Internet ne déploie pas SearXNG : la route
  y rend 503.

## Tests d'invariant

- `tests/domain/test_websearch_model.py` : tailles des listes, requête déterministe
  bâtie sur les seuls libellés, requête courte réduite au premier référentiel, refus de
  tout code inconnu ou texte libre.
- `tests/application/test_procedure_web_search_usecase.py` : deux requêtes avec un
  référentiel, une sans ; alternance, dédoublonnage et plafond ; une requête en échec
  laisse servir l'autre ; rien des requêtes ni des résultats au journal.
- `infra/onprem/tests/run-tests.sh` : empreinte du réglage posée sur le pod SearXNG.
- `tests/domain/test_web_result_sanitizer.py` : balises, scripts, entités, caractères
  de contrôle, longueurs, adresses non http(s).
- `tests/infrastructure/test_searxng_web_search.py` : une seule requête vers
  `/search`, trois champs lus, redirection non suivie, réponses inexploitables en
  indisponibilité.
- `tests/presentation/test_websearch_router.py` : 401 sans jeton, 422 sur tout champ
  hors liste (dont `contexte` et `organisation`), 503 sans moteur.

## Références

- CLAUDE.md §11 (OWASP Top 10 et LLM Top 10), §12, §18.2 #4, §22 #13.
- SearXNG, « Search API » (format JSON) et « settings.yml ».
