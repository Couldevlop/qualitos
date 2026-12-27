# Mettre qualitos.fr en ligne

Le site de présentation et la préproduction vivent sur **la même machine**
(`62.238.11.20`) et ne partagent rien d'autre : namespaces séparés, images
séparées, ingress séparés. Déployer l'un ne touche pas l'autre, et
`preprod.qualitos.openlabconsulting.com` reste disponible pour les
démonstrations exactement comme aujourd'hui.

```
                    62.238.11.20  (k3s, ingress-nginx, cert-manager)
                            │
          ┌─────────────────┴──────────────────┐
          │                                    │
  qualitos.fr                    preprod.qualitos.openlabconsulting.com
  namespace qualitos-site              namespace qualitos-preprod
  ├── site          (nginx statique)   └── la plateforme (inchangée)
  └── site-contact  (formulaire)
```

---

## 1. DNS, chez OVH

Dans l'espace client OVH → **Noms de domaine → qualitos.fr → Zone DNS**, créer
ou modifier **deux** enregistrements :

**La zone, relevée le 2026-11-06** — et ce qu'il advient de chaque ligne :

| Enregistrement                    | Valeur                        | Sort        |
| --------------------------------- | ----------------------------- | ----------- |
| `NS qualitos.fr`                  | `dns103` / `ns103.ovh.net`    | garder      |
| `A qualitos.fr`                   | `213.186.33.5`                | **→ 62.238.11.20** |
| `A www.qualitos.fr`               | `213.186.33.5`                | **→ 62.238.11.20** |
| `TXT qualitos.fr`                 | `"1\|www.qualitos.fr"`        | **disparaît** avec la redirection |
| `TXT www.qualitos.fr`             | `"3\|welcome"`                | **disparaît** avec la page d'accueil OVH |
| `CNAME ftp.qualitos.fr`           | `qualitos.fr`                 | laisser (inoffensif) |
| `MX qualitos.fr`                  | `mx0..mx3.mail.ovh.net`       | **ne pas toucher** |
| `SPF qualitos.fr`                 | `v=spf1 include:mx.ovh.com ~all` | **ne pas toucher** |
| `SRV _autodiscover._tcp`          | `zimbra1.mail.ovh.net`        | **ne pas toucher** |
| `CNAME ovhmo-selector-1._domainkey` | `…5079319.cy.dkim.mail.ovh.net` | **ne pas toucher** |
| `CNAME ovhmo-selector-2._domainkey` | `…5079320.cy.dkim.mail.ovh.net` | **ne pas toucher** |

Les six dernières lignes font fonctionner `contact@qualitos.fr`. Déplacer un
enregistrement A ne les concerne pas : A et MX sont indépendants.

Les deux `ovhmo-selector-*._domainkey` sont la **signature DKIM** de la boîte.
Elles méritent un avertissement à part parce qu'elles ne sont pas rangées avec
le courrier : l'interface OVH les affiche dans le même écran **Redirection** que
les deux redirections à supprimer, juste au-dessus. Les emporter dans le même
geste ne casse pas l'envoi — c'est pire : les messages partent toujours, non
signés, et finissent en indésirables sans que rien ne le signale. Vérifié le
2026-11-06, les deux alias répondent bien.

Les deux `TXT` en `1|…` et `3|…` ne sont **pas** à supprimer à la main. Ce sont
des marqueurs qu'OVH pose et réécrit lui-même : les effacer dans la zone les
fait revenir. On retire la fonction qui les a créés, et ils partent avec elle.

**Attention à l'ordre** : retirer la redirection peut emporter l'enregistrement
A du domaine nu. S'il a disparu, il faut alors le **créer** et non le modifier.

État visé :

```
A      qualitos.fr        62.238.11.20     TTL 600
A      www.qualitos.fr    62.238.11.20     TTL 600
MX, SPF, SRV, NS                            inchangés
```

Il n'y a **rien à router** : `213.186.33.5` est l'adresse d'un hébergement
mutualisé OVH, pas une machine à nous, et on ne renvoie pas de trafic depuis
elle. C'est le NOM qu'on déplace. Deux gestes, **dans cet ordre** :

1. **Supprimer les DEUX redirections**, dans le même écran.
   *Espace client → Noms de domaine → qualitos.fr → onglet **Redirection**.*
   Relevé le 2026-11-06, cet écran liste exactement :

   | Domaine             | Type                      | Cible             | Geste |
   | ------------------- | ------------------------- | ----------------- | ----- |
   | `qualitos.fr`       | Redirection **visible**   | `www.qualitos.fr` | **supprimer** |
   | `www.qualitos.fr`   | Redirection **invisible** | `welcome`         | **supprimer** |
   | `ftp.qualitos.fr`   | Vers un domaine (CNAME)   | `qualitos.fr`     | laisser |
   | `ovhmo-selector-1…` | Vers un domaine (CNAME)   | `…dkim.mail.ovh.net` | **ne pas toucher** |
   | `ovhmo-selector-2…` | Vers un domaine (CNAME)   | `…dkim.mail.ovh.net` | **ne pas toucher** |

   Les deux premières lignes seulement. C'est bien d'ici que part la page
   d'accueil `welcome` de `www` — pas du **Multisite** de l'hébergement, où on
   la chercherait d'instinct : OVH l'a posée comme une redirection « invisible »
   (un cadre qui affiche une autre page sans changer l'adresse), et c'est la
   même interface qui la retire.

2. **Poser les deux A** vers `62.238.11.20`.
   *Noms de domaine → qualitos.fr → onglet **Zone DNS**.*

Le sous-domaine vide désigne le domaine nu (`qualitos.fr`). Si un enregistrement
A existe déjà vers une page de redirection OVH ou un hébergement « Start10M »,
**le modifier** plutôt qu'en ajouter un second : deux A pour un même nom
répartissent le trafic entre les deux, et une visite sur deux tomberait sur
l'ancienne page.

Vérifier la propagation avant d'aller plus loin — tant qu'elle n'est pas faite,
le certificat ne peut pas être émis :

```bash
dig +short qualitos.fr      # doit répondre 62.238.11.20
dig +short www.qualitos.fr  # idem
```

Compter de quelques minutes à deux heures. Un TTL de 600 s rend les corrections
rapides ; il pourra être remonté à 3600 une fois tout vérifié.

---

## 2. La boîte contact@qualitos.fr

**Faite.** La boîte existe et les MX d'OVH sont en place dans la zone. Il ne
reste qu'à donner son mot de passe au service, à l'étape suivante.

Pour mémoire, si elle devait être recréée : espace client → **Emails →
qualitos.fr → Comptes e-mail → Ajouter un compte** (MX Plan, gratuit avec un
`.fr`).

Les réglages SMTP d'OVH :

| Réglage        | Valeur                                         |
| -------------- | ---------------------------------------------- |
| Serveur        | `ssl0.ovh.net`                                 |
| Port           | `465` (TLS implicite) — ou `587` avec STARTTLS |
| Identifiant    | l'adresse complète, `contact@qualitos.fr`      |
| Authentifcation| mot de passe de la boîte                       |

> **L'expéditeur est notre propre adresse, jamais celle du visiteur.** Envoyer
> au nom du domaine d'un prospect fait rejeter le message par SPF et DMARC, et
> la boîte ne reçoit rien. C'est `Reply-To` qui porte l'adresse du visiteur :
> répondre depuis la boîte tombe donc bien chez lui.

Les **MX** (`mx0` à `mx3.mail.ovh.net`) et le **SPF**
(`v=spf1 include:mx.ovh.com ~all`) sont **déjà en place** dans la zone : rien à
faire de ce côté, et surtout rien à y changer en déplaçant les A.

Il n'y a pas d'enregistrement **DMARC**. Ce n'est pas bloquant — SPF suffit pour
que les messages partent et arrivent — mais en ajouter un améliore la
délivrabilité le jour où le volume monte :

```
TXT   _dmarc   "v=DMARC1; p=none; rua=mailto:contact@qualitos.fr"
```

---

## 3. Le secret du relais, sur le nœud

Il est créé **une fois**, à la main, et n'est pas versionné (§18.2.3).

Le mot de passe est **saisi à l'invite**, jamais écrit dans la ligne de
commande : une ligne tapée reste dans l'historique du shell, et une ligne
collée dans un outil reste dans sa trace. `read -rs` ne l'affiche pas et ne le
garde nulle part.

```bash
ssh root@62.238.11.20
export KUBECONFIG=/etc/rancher/k3s/k3s.yaml

kubectl create namespace qualitos-site 2>/dev/null || true

read -rsp 'Mot de passe de contact@qualitos.fr : ' MDP && echo
kubectl -n qualitos-site create secret generic site-contact-smtp   --from-literal=SMTP_HOTE=ssl0.ovh.net   --from-literal=SMTP_UTILISATEUR=contact@qualitos.fr   --from-literal=SMTP_MOT_DE_PASSE="$MDP"   --from-literal=SMTP_EXPEDITEUR=contact@qualitos.fr   --from-literal=SMTP_DESTINATAIRE=contact@qualitos.fr
unset MDP
```

**Le port n'est pas ici.** `SMTP_PORT` et `SMTP_TLS_IMPLICITE` sont posés dans
`infra/k8s/site/site.yaml`, où ils se relisent et se versionnent : ce ne sont
pas des secrets, et les garder dans celui-ci les rendait intouchables depuis le
dépôt. Un secret existant qui porterait encore un `SMTP_PORT` n'est pas un
problème — le `env` du manifeste prime sur l'`envFrom` du secret.

Le service **refuse de démarrer** si ce secret manque ou s'il est incomplet.
C'est voulu : un formulaire qui répond « merci » sans que rien ne parte est la
pire des pannes, parce qu'elle est invisible là où elle coûte le plus.

Pour changer le mot de passe plus tard : supprimer le secret, le recréer avec
la commande ci-dessus, puis redémarrer le service — il ne lit sa configuration
qu'au démarrage.

```bash
kubectl -n qualitos-site delete secret site-contact-smtp
# …recréer…
kubectl -n qualitos-site rollout restart deployment/site-contact
```

Et refaire l'envoi d'essai du §6 : c'est le seul contrôle qui prouve que la
chaîne complète tient.

---

## 4. Déploiement

Rien de particulier à faire : **le cluster tire**. Le minuteur systemd qui
déploie déjà la préproduction (`infra/k8s/auto-deploy.sh`) applique aussi
`infra/k8s/site/deploy.sh` au même tag, dans le namespace `qualitos-site`.

Pour le lancer à la main (première mise en ligne, ou reprise) :

```bash
ssh root@62.238.11.20
cd /var/lib/qualitos/deploy
export KUBECONFIG=/etc/rancher/k3s/k3s.yaml
./infra/k8s/site/deploy.sh "$(cat .deployed)"
```

Le site **ne peut pas faire échouer** le déploiement de l'application : il passe
après, et son échec est journalisé sans remettre en cause ce qui est déjà en
place. Pour le désactiver complètement, poser `QOS_DEPLOY_SITE=0` dans
`/etc/qualitos/deploy.env`.

---

## 5. Le certificat

cert-manager le demande automatiquement à Let's Encrypt dès que l'ingress est
appliqué **et** que le DNS pointe sur le nœud. Suivre l'émission :

```bash
kubectl -n qualitos-site get certificate qualitos-fr-tls
kubectl -n qualitos-site describe certificate qualitos-fr-tls | tail -20
```

`READY=True` au bout d'une à deux minutes. S'il reste à `False` :

| Ce qu'on lit                              | Ce que c'est                                         |
| ----------------------------------------- | ---------------------------------------------------- |
| `no such host` / `NXDOMAIN`               | le DNS n'est pas encore propagé — attendre           |
| challenge en `pending` sur `www`          | l'enregistrement A de `www` manque                   |
| `too many certificates already issued`    | quota Let's Encrypt (5 par domaine et par semaine)   |

---

## 6. Vérification

```bash
curl -I https://qualitos.fr                 # 200, et HSTS posé par l'ingress
curl -I https://www.qualitos.fr             # 308 vers https://qualitos.fr
curl -s https://qualitos.fr/robots.txt      # doit nommer le sitemap
curl -s -o /dev/null -w '%{http_code}\n' https://qualitos.fr/healthz   # 200

# Le formulaire, pour de vrai — le message doit arriver dans la boîte.
curl -s -X POST https://qualitos.fr/api/contact \
  -H 'Content-Type: application/json' \
  -d '{"nom":"Essai de mise en ligne","courriel":"votre.adresse@exemple.fr","besoin":"Test"}'
# → {"message":"Demande reçue."}
```

Puis dans un navigateur : remplir le formulaire de la page et vérifier que le
message arrive. **Le faire une fois après chaque changement de mot de passe de
la boîte** — c'est le seul contrôle qui prouve que la chaîne complète tient.

### Si l'envoi répond 502

Le service journalise la raison, et elle ne sort jamais dans la réponse HTTP :

```bash
kubectl -n qualitos-site logs deployment/site-contact | grep -v healthz | tail
```

`envoi SMTP impossible : timed out` désigne le réseau, pas les identifiants :
le relais n'a jamais répondu. **L'hébergeur filtre le 465 et le 25 en sortie**
(mesuré le 2026-11-07) ; c'est pourquoi la configuration vise le 587. Pour
refaire la mesure depuis le pod lui-même, là où elle compte :

```bash
kubectl -n qualitos-site exec deployment/site-contact -- python -c "
import socket
for p in (465, 587):
    s = socket.socket(); s.settimeout(8)
    try: s.connect(('ssl0.ovh.net', p)); print(p, s.recv(80)[:40])
    except Exception as e: print(p, type(e).__name__, e)
    finally: s.close()
"
```

Une bannière `220 GARM-...` dit que le port passe. Un `TimeoutError` dit qu'il
est filtré. Une erreur d'authentification, elle, viendrait du relais et se
lirait `535` : c'est là, et seulement là, que le mot de passe est en cause.

Et vérifier que la démonstration n'a pas bougé :

```bash
curl -I https://preprod.qualitos.openlabconsulting.com
```

---

## 7. Ce qui protège le formulaire

Il est public et sans authentification. Quatre bornes, toutes testées
(`apps/site-contact/tests/`) :

- **Cinq demandes par heure et par adresse**, lue dans `X-Forwarded-For` — sans
  quoi tout le monde partagerait le quota du proxy. C'est le **dernier** maillon
  de la liste qui est retenu, pas le premier : la liste s'allonge par la droite,
  et le maillon de gauche est celui que l'appelant a écrit lui-même. Le lire
  laisserait un robot changer d'identité à chaque requête, et la borne ne
  bornerait plus personne.

  > Cela suppose **un seul proxy de confiance** devant le service, qui ajoute
  > l'adresse réelle de la connexion (`$proxy_add_x_forwarded_for`, le défaut
  > d'ingress-nginx). Si le contrôleur passait un jour à
  > `use-forwarded-headers: true`, ou si un second proxy s'intercalait,
  > relire cette hypothèse. L'erreur, dans ce cas, resserre la limite au lieu de
  > l'ouvrir — tout le monde partagerait un compteur — ce qui se voit.
- **Un piège à robots** : un champ invisible que le formulaire laisse vide. S'il
  revient rempli, le service répond « reçu » sans rien envoyer. Lui dire qu'il
  a été repéré ne ferait que lui apprendre à mieux se cacher.
- **Des longueurs bornées**, et le refus des retours à la ligne dans les champs
  courts : un `\nBcc:` dans le champ « nom » ajouterait un destinataire au
  message.
- **32 ko de corps au plus**, refusés sans même être analysés.

Rien n'est stocké, rien du contenu n'est journalisé (§22-9) : ce sont les
coordonnées d'un tiers. On note qu'une demande est passée, pas qui l'a envoyée.

---

## 8. En cas de panne

```bash
kubectl -n qualitos-site get pods
kubectl -n qualitos-site logs deployment/site-contact --tail=50
kubectl -n qualitos-site logs deployment/site --tail=50
```

| Symptôme                                   | Cause la plus probable                                    |
| ------------------------------------------ | --------------------------------------------------------- |
| `site-contact` en `CrashLoopBackOff`       | secret absent ou incomplet — le service le dit au démarrage |
| Le formulaire répond **502**               | le relais refuse : mot de passe changé, ou compte bloqué   |
| Le formulaire répond **429**               | limite de débit atteinte depuis cette connexion            |
| La page s'affiche sans style               | la CSP de l'ingress a été écrasée — voir l'annotation `configuration-snippet` |
| `404` sur `/api/contact`                   | la règle de chemin est passée après la règle fourre-tout `/` |

Le repli reste en place côté navigateur : si le service ne répond pas, le
formulaire ouvre la messagerie du visiteur avec la demande déjà rédigée. Rien de
ce qui a été écrit n'est perdu.

---

## 9. Questionnaire de devis, administration et audience (ADR 0164)

Tout ce qui suit est **facultatif pour le site** : sans ces secrets, `deploy.sh` le
dit et continue ; le questionnaire de devis répond « indisponible » et la page
d'administration n'existe pas. Le formulaire de démonstration n'en dépend pas.

### 9.1 DNS

Un enregistrement `A` **`stats.qualitos.openlabconsulting.com`** vers le nœud (`62.238.11.20`),
dans la zone Cloudflare d'`openlabconsulting.com`, en « DNS only » (sans proxy),
comme pour la préprod. Le certificat de ce nom est demandé par cert-manager à
l'application de `audience-et-donnees.yaml`.

### 9.2 Secrets, sur le nœud

Les mots de passe sont tirés au hasard sur le nœud et ne sont jamais saisis ni
affichés. En hexadécimal : le mot de passe d'Umami entre dans une adresse
`postgresql://`, où un caractère spécial casserait la lecture.

```bash
kubectl -n qualitos-site create secret generic site-postgres \
  --from-literal=POSTGRES_PASSWORD="$(openssl rand -hex 32)" \
  --from-literal=SITE_CONTACT_PG_MOT_DE_PASSE="$(openssl rand -hex 32)" \
  --from-literal=UMAMI_PG_MOT_DE_PASSE="$(openssl rand -hex 32)"

kubectl -n qualitos-site create secret generic site-umami \
  --from-literal=APP_SECRET="$(openssl rand -hex 32)"
```

Le secret `site-postgres` n'est lu qu'au **premier** démarrage de la base, qui crée
les deux bases et leurs comptes. Le changer ensuite ne change pas les mots de passe
déjà en base.

### 9.3 Le compte d'administration

Le titulaire le crée lui-même, et personne d'autre ne connaît son mot de passe :

```bash
python -m pip install argon2-cffi pyotp qrcode
python apps/site-contact/outils/compte_admin.py --identifiant <identifiant choisi> --creer
```

Le script demande le mot de passe deux fois sans l'afficher, montre une seule fois
le QR code à scanner dans l'application d'authentification, puis crée le secret
`site-admin` (identifiant, empreinte Argon2id, secret TOTP) sans rien laisser dans
l'historique du shell. Ensuite :

```bash
kubectl -n qualitos-site rollout restart deployment/site-contact
```

La page est à `https://qualitos.fr/api/contact/admin/connexion`. Elle n'est liée
depuis aucune page du site. Pour changer de mot de passe ou de téléphone, relancer
le script : il remplace le secret.

Un **second compte**, de rédaction, existe en option. Il n'accède pas aux demandes
de devis, ni à l'export, ni au journal (« Accès refusé ») ; après connexion il arrive
sur la page « Articles ». Son titulaire le crée lui-même, avec son propre mot de passe
et son propre téléphone, de la même manière :

```bash
python apps/site-contact/outils/compte_admin.py --identifiant <identifiant du rédacteur> --role redaction --creer
kubectl -n qualitos-site rollout restart deployment/site-contact
```

Le script crée le secret `site-redaction` (`SITE_REDACTION_IDENTIFIANT`, `_HACHE`,
`_TOTP`). Son identifiant doit différer de celui du compte d'administration ; sinon,
ou si le secret est incomplet, ce compte reste fermé, le service l'indique au
démarrage et le compte d'administration fonctionne normalement.

### 9.4 Durée de conservation des demandes de devis

**À fixer par le responsable du traitement** : `DEVIS_CONSERVATION_JOURS` dans
`infra/k8s/site/site.yaml`, en jours. Vide, aucune demande n'est effacée.

### 9.5 Umami : premier accès

1. Ouvrir `https://stats.qualitos.openlabconsulting.com/websites?locale=fr-FR` (en français ; le choix est
   retenu par le navigateur) et se connecter avec le compte par défaut
   d'Umami, `admin` / `umami` (créé par sa première migration,
   `prisma/migrations/01_init`) ; **changer son mot de passe immédiatement** :
   il est public.
2. Déclarer le site, domaine `qualitos.fr`. Umami lui attribue un identifiant.
3. Le publier pour le site :

   ```bash
   kubectl -n qualitos-site create configmap site-audience \
     --from-literal=identifiant=<identifiant du site dans Umami>
   ```

   Le pod du site voit la ConfigMap en une à deux minutes, sans redémarrage.
   `https://qualitos.fr/audience/identifiant` doit alors répondre l'identifiant.

Les visites par pays, par jour et par mois se lisent sur la page du site dans ce
tableau de bord, en choisissant la période. La page d'administration du site y
renvoie.

### 9.6 Vérifications

```bash
# Le questionnaire est ouvert (400 attendu : pas de jeton).
curl -s -o /dev/null -w '%{http_code}\n' -X POST https://qualitos.fr/api/contact/devis \
  -H 'Content-Type: application/json' -d '{}'
# L'administration existe et n'est pas indexable.
curl -sI https://qualitos.fr/api/contact/admin/connexion | grep -iE 'x-robots-tag|content-security'
# Le script d'audience est servi par le domaine.
curl -sI https://qualitos.fr/script.js | head -1
```

| Symptôme | Cause la plus probable |
| --- | --- |
| Le devis répond **503** | secret `site-postgres` absent, ou base pas encore prête |
| `404` sur `/api/contact/admin/connexion` | secret `site-admin` absent ou incomplet — le service le dit au démarrage |
| Connexion « Trop de tentatives » | verrou de 15 minutes après 5 échecs (1 heure après 20 pour le compte) |
| Code refusé alors qu'il est juste | heure du téléphone décalée de plus de 30 s, ou code déjà utilisé : attendre le suivant |
| Aucune visite dans Umami | ConfigMap `site-audience` absente, ou identifiant différent de celui du site déclaré |
| Une demande marquée **« En échec »** dans la colonne « Courriel d'alerte » | le relais SMTP a refusé l'alerte : la demande est en base mais l'équipe n'a reçu aucun courriel. La raison affichée est le nom de l'erreur et, s'il y en a un, le code SMTP (`SMTPAuthenticationError (535)` : identifiants du secret SMTP). Traiter la demande depuis sa fiche |
| « Courriel d'alerte : Inconnue » | demande reçue avant que l'issue de l'envoi ne soit enregistrée, ou base tombée entre l'enregistrement et la note de l'issue (le journal du pod le dit) : vérifier la boîte `contact@qualitos.fr` |


---

## 10. Sauvegarde de la base du site

Un CronJob `site-postgres-backup` vide chaque nuit à 02h30 UTC la base
`site_contact` (demandes de devis, administration) dans le volume
`site-postgres-backups`, au format `pg_dump -Fc`. **Sept nuits** sont gardées :
les fichiers d'articles pourraient porter quatorze vidages à près de 3 Go.

Ce qui n'est PAS couvert :

- la base `umami` (mesure d'audience) ;
- les rôles : `init.sh` recrée `site_contact` et `umami` sur un volume vide ;
- la perte du nœud : les vidages vivent sur son disque, comme ceux de la
  plateforme.

### 10.1 Vérifier

```bash
kubectl -n qualitos-site get cronjob site-postgres-backup
kubectl -n qualitos-site get jobs -l app=site-postgres-backup
# Lancer un vidage tout de suite, sans attendre la nuit.
kubectl -n qualitos-site create job --from=cronjob/site-postgres-backup sauvegarde-manuelle
kubectl -n qualitos-site logs job/sauvegarde-manuelle
# Attendu : « site_contact : <taille> octets » puis « sauvegarde <date> terminee ».
kubectl -n qualitos-site delete job sauvegarde-manuelle
```

Un fichier `site_contact.dump.partiel` resté dans un dossier du jour est un
vidage interrompu : il ne doit jamais être restauré.

### 10.2 Restaurer

Un pod jetable monte le volume de vidages en lecture seule et rejoue le fichier
avec le compte `site_contact`, dont le mot de passe vient du secret.
`--clean --if-exists` remplace les objets existants : arrêter d'abord le service
qui écrit si l'on restaure sur une base vivante.

```bash
JOUR=2026-12-25   # le dossier du vidage choisi
kubectl -n qualitos-site scale deployment/site-contact --replicas=0
kubectl -n qualitos-site run restauration-site --restart=Never --rm -i \
  --image=postgres:17-alpine@sha256:69bacad2d537e24ac7f3e54cf875c3f0c2e8a985a40db3f63d27ab777748cd67 \
  --overrides='{"spec":{"securityContext":{"runAsUser":70,"runAsGroup":70,"runAsNonRoot":true},
    "volumes":[{"name":"b","persistentVolumeClaim":{"claimName":"site-postgres-backups","readOnly":true}}],
    "containers":[{"name":"restauration-site","image":"postgres:17-alpine@sha256:69bacad2d537e24ac7f3e54cf875c3f0c2e8a985a40db3f63d27ab777748cd67",
      "command":["pg_restore","-h","site-postgres","-U","site_contact","-d","site_contact","--clean","--if-exists","--no-owner","/backups/'$JOUR'/site_contact.dump"],
      "env":[{"name":"PGPASSWORD","valueFrom":{"secretKeyRef":{"name":"site-postgres","key":"SITE_CONTACT_PG_MOT_DE_PASSE"}}}],
      "volumeMounts":[{"name":"b","mountPath":"/backups","readOnly":true}]}]}}'
kubectl -n qualitos-site scale deployment/site-contact --replicas=1
```

### 10.3 Répétition locale (sans cluster)

Le script du CronJob se rejoue avec deux PostgreSQL 17 jetables ; c'est ce qui a
éprouvé la sauvegarde avant sa mise en ligne :

```bash
IMG=postgres:17-alpine@sha256:69bacad2d537e24ac7f3e54cf875c3f0c2e8a985a40db3f63d27ab777748cd67
docker network create essai-sauv
docker run -d --name essai-sauv-a --network essai-sauv --network-alias site-postgres -e POSTGRES_PASSWORD=admin-jetable $IMG
docker run -d --name essai-sauv-b --network essai-sauv -e POSTGRES_PASSWORD=admin-jetable $IMG
# Compte, base et une demande fictive dans la source.
docker exec essai-sauv-a psql -U postgres -c "CREATE ROLE site_contact LOGIN PASSWORD 'mdp-jetable'" -c "CREATE DATABASE site_contact OWNER site_contact"
docker exec -e PGPASSWORD=mdp-jetable essai-sauv-a psql -h localhost -U site_contact -d site_contact \
  -c "CREATE TABLE devis(id serial primary key, societe text)" -c "INSERT INTO devis(societe) VALUES ('Société Fictive')"
# Le script du CronJob, extrait du manifeste, dans les conditions du pod.
docker volume create essai-sauv-vol
docker run --rm --user 0 -v essai-sauv-vol:/backups --entrypoint chown $IMG 70:70 /backups
python infra/onprem/compose/extract-script.py infra/k8s/site/audience-et-donnees.yaml '^kind: CronJob' '^\s+- \|' > site-backup.sh
docker run --rm --network essai-sauv --user 70:70 --read-only --tmpfs /tmp --cap-drop ALL \
  -e PGHOST=site-postgres -e PGUSER=site_contact -e PGPASSWORD=mdp-jetable \
  -v essai-sauv-vol:/backups --entrypoint /bin/sh $IMG -c "$(cat site-backup.sh)"
# Restauration dans la seconde base, puis relecture de la ligne.
docker exec essai-sauv-b psql -U postgres -c "CREATE ROLE site_contact LOGIN PASSWORD 'autre'" -c "CREATE DATABASE site_contact OWNER site_contact"
docker run --rm --network essai-sauv --user 70:70 -e PGPASSWORD=admin-jetable -v essai-sauv-vol:/backups:ro $IMG \
  pg_restore -h essai-sauv-b -U postgres -d site_contact --no-owner --role=site_contact /backups/$(date -u +%Y-%m-%d)/site_contact.dump
docker exec essai-sauv-b psql -U postgres -d site_contact -c "SELECT * FROM devis"
# Nettoyage.
docker rm -f essai-sauv-a essai-sauv-b; docker volume rm essai-sauv-vol; docker network rm essai-sauv
```

---

## 11. Les articles (ADR 0178)

La rubrique `/articles` existe dès que la base du site est en place (§9.2). Elle ne demande
aucun secret de plus. La rédaction se fait dans l'administration, menu « Articles », avec le
compte d'administration ou le compte de rédaction (§9.3).

### 11.1 Mise en service, une fois

1. **Vérifier la place sur le nœud** avant de déployer (`df -h /`) : les fichiers des articles
   peuvent occuper 200 Mio en base, et chaque nuit gardée en porte une copie (§10).
2. Déployer (§4). Les tables se créent seules à la première requête.
3. Faire créer le compte de rédaction **par son titulaire** (§9.3). Facultatif : le compte
   d'administration rédige aussi.
4. Contrôler (§11.3), puis publier le premier article et en vérifier l'aperçu en collant son
   adresse dans un outil d'aperçu de lien, par exemple celui de LinkedIn.

### 11.2 Publier

- **Nouvel article**, puis « Enregistrer » : c'est un brouillon, invisible du public.
- L'image et le PDF se joignent ensuite, sur la page de l'article. Une image demande son texte
  de remplacement.
- « Aperçu » montre le rendu. « Publier maintenant » ou « Programmer » porte sur le texte
  **enregistré**. L'heure est celle de Paris.
- Une fois l'article sorti, son adresse et sa date ne changent plus. « Retirer du site » le rend
  introuvable ; « Republier » le remet à sa place. Seul un article jamais sorti se supprime.

### 11.3 Vérifier

```bash
curl -s -o /dev/null -w '%{http_code}\n' https://qualitos.fr/articles              # 200
curl -s https://qualitos.fr/articles/sitemap.xml                                   # les seuls publiés
curl -sI https://qualitos.fr/articles | grep -i content-security                   # la politique du site
curl -s -o /dev/null -w '%{http_code}\n' https://qualitos.fr/api/contact/admin/articles   # 303 vers la connexion
curl -s https://qualitos.fr/robots.txt                                             # deux lignes Sitemap
```

Les visites se lisent dans Umami (§9.5), page par page.

| Symptôme | Cause la plus probable |
| --- | --- |
| `404` sur `/articles`, page en JSON | base non configurée : secret `site-postgres` absent |
| `404` de nginx sur `/articles` | l'ingress `qualitos-site-articles` n'est pas appliqué |
| « Articles indisponibles » (**503**) | la base du site ne répond pas ; l'accueil et le formulaire de démonstration ne sont pas touchés |
| « Trop de téléchargements en cours » (**503**) | seize fichiers déjà en cours d'envoi : réessayer |
| **413** à l'envoi d'un fichier | plus de 13 Mo, enveloppe comprise |
| **403** de nginx, sans la page de l'administration, à l'enregistrement | le pare-feu applicatif du contrôleur d'ingress a refusé le contenu. Revenir en arrière pour retrouver le texte, et relever la règle dans le journal du contrôleur |
| « Article modifié entre-temps » (**409**) | quelqu'un l'a enregistré depuis l'ouverture de la page : copier la saisie réaffichée et reprendre sur la version actuelle |
| « place prévue » atteinte (**422**) | 200 Mio de fichiers : enlever le PDF d'un article ancien |
