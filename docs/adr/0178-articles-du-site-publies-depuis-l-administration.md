# ADR 0178 — Les articles du site, publiés depuis l'administration

- **Statut** : Proposé
- **Date** : 2026-12-27
- **Modifié par** : ADR 0180 (décision 1.4, script des pages de rédaction, images dans le texte)
- **Portée** : `apps/site-contact` (paquet `articles`, comptes d'administration, `base.py`),
  `apps/site` (menu, pied, `robots.txt`, `styles.css`), `infra/k8s/site`
  (`site.yaml`, `audience-et-donnees.yaml`)
- **S'appuie sur** : ADR 0118 (protections du formulaire), ADR 0164 (administration du site
  et mesure d'audience)

## Contexte

Le site n'avait qu'une page d'accueil et le questionnaire de devis. Une publication n'y avait
pas d'adresse propre, donc pas d'aperçu correct quand on en partage le lien. Les fondateurs
veulent rédiger, programmer, corriger et retirer un article sans déploiement, et confier la
rédaction à une personne qui ne voit pas les demandes de devis.

Contraintes : `site-contact` tourne en un exemplaire, racine en lecture seule, 256 Mio ;
l'administration n'exécute aucun script ; les robots d'aperçu non plus.

## Options écartées

- **Un fichier HTML par article dans le dépôt** : un déploiement complet par article, pas
  d'heure de sortie.
- **Un outil de blog tiers** : un service de plus à tenir à jour, en mémoire et en disque, sur
  une machine déjà chargée.

## Décision

### 1. La rubrique

1. Les articles vivent dans la base du site et sont **rendus au serveur** par `site-contact` :
   `/articles` (douze par page), `/articles/<adresse>`, `/articles/sitemap.xml`. Balises
   `og:`, `twitter:` et `canonical` en adresses absolues.
2. **L'état se déduit de la date** à chaque lecture (brouillon, programmé, publié, retiré) :
   aucune tâche planifiée à surveiller. L'heure se saisit à Paris et se conserve en UTC.
3. L'adresse est figée à la sortie. Un article sorti se retire, il ne se supprime pas.
   Brouillon, programmé, retiré ou inconnu : le public reçoit le même 404, fichiers compris.
4. **Texte** : syntaxe réduite (intertitre, liste, gras, lien), échappée avant d'être
   analysée ; aucune balise n'est acceptée.
5. **Rien ne se perd** : session expirée, version dépassée ou base en panne, la page de refus
   rend la saisie à copier. Deux personnes sur le même article : le second enregistrement est
   refusé.

### 2. Les fichiers

1. Une image (PNG ou JPEG, 2 Mio) et un PDF (10 Mio) par article, 200 Mio au total, rangés en
   base. Le type se lit aux premiers octets ; le type servi et le nom viennent du serveur.
2. L'envoi a son propre formulaire : session, puis taille annoncée, **avant** de lire le corps.
   `python-multipart` est la seule dépendance ajoutée pour cela (avec `tzdata` pour l'heure de
   Paris) ; un `/tmp` éphémère de 64 Mio reçoit le fichier pendant l'analyse.
3. Diffusion par tranches de 256 Kio, **seize envois à la fois** ; au-delà de cinq secondes
   d'attente, 503 et `Retry-After`. Les lectures en base de la rubrique ont leurs propres fils,
   pour ne pas priver la sonde de vitalité ni le formulaire de démonstration.
4. Un lien vidéo mène à la publication d'origine ; aucune vidéo n'est hébergée.

### 3. Deux comptes

`admin` voit tout ; `redaction`, facultatif, ne voit que les articles (403 ailleurs). Chacun a
son mot de passe, son code à usage unique et son verrou. Le journal nomme le compte, l'événement
et l'identifiant de l'article, jamais le titre ni le texte.

### 4. L'acheminement

- `qualitos-site-articles` : `/articles`, politique de contenu du site, réponses mises en tampon
  par l'ingress pour qu'un visiteur lent ne garde pas une place.
- `qualitos-site-admin-articles` : `/api/contact/admin/articles`, protections de
  l'administration, corps porté à 13 Mio. Les autres pages d'administration gardent 16 Kio.

### 5. La sauvegarde

La base du site est vidée chaque nuit et sept nuits sont gardées, sur le disque du nœud.

## Conséquences

- La base du site porte désormais du contenu public. En panne, la rubrique répond 503 ; l'accueil
  et le formulaire de démonstration ne changent pas.
- Un fichier retiré peut rester jusqu'à une heure dans le cache d'un navigateur.
- La perte du nœud emporte la base et ses sauvegardes.
- La politique de contenu du site est écrite à quatre endroits (`nginx.conf`, deux ingress,
  `web_public.py`) ; un contrôle refuse qu'ils divergent.
- Pas de commentaires, de recherche, de catégories, de flux ni d'image au milieu du texte.

## Vérification

`tests/test_articles_*.py` et `tests/test_admin_web.py` (`apps/site-contact`), base réelle comprise ;
rubrique « site : articles » de `infra/onprem/tests/run-tests.sh` pour les manifestes.
