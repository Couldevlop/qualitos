# ADR 0180 — L'éditeur visuel des articles et la ligne « Flash info »

- **Statut** : Proposé
- **Date** : 2026-12-28
- **Portée** : `apps/site-contact` (paquet `articles`, `editeur/`, `base.py`, `Dockerfile`),
  `apps/site` (`styles.css`, `index.html`, `depeche.js`), `infra/k8s/site/site.yaml`
- **Remplace, dans l'ADR 0178** : la décision 1.4 (syntaxe réduite), « l'administration n'exécute
  aucun script » pour les seules pages de rédaction, et « pas d'image au milieu du texte ». Tout le
  reste de l'ADR 0178 tient.

## Contexte

La saisie d'un article était un champ de texte avec quelques signes à retenir : ni couleur, ni
tableau, ni image dans le texte, et rien ne montrait le résultat avant l'aperçu. Les fondateurs
veulent rédiger comme dans un traitement de texte, coller depuis Word, et annoncer le dernier
article sur l'accueil sans l'alourdir.

## Options écartées

- **Écrire un éditeur** : `contenteditable` seul se comporte différemment d'un navigateur à l'autre ;
  c'est un produit en soi.
- **Un éditeur hébergé par un tiers** : le texte et les images quitteraient notre serveur.
- **Garder l'ancienne syntaxe en base et la traduire à l'ouverture** : elle ne sait pas dire un
  tableau, une couleur ou la place d'une image.
- **Enregistrer un document JSON** plutôt que du HTML : le service devrait refaire le rendu de
  chaque élément. Le HTML restreint s'affiche tel quel et se contrôle par une liste blanche.

## Décision

### 1. L'éditeur

1. **Tiptap 3 / ProseMirror**, extensions sous licence MIT seulement, versions figées par
   `package-lock.json`. Un étage du `Dockerfile` le construit ; l'image livrée ne reçoit que le
   résultat, et rien de construit n'entre dans le dépôt. Les licences partent avec les fichiers.
   Polices (Archivo, IBM Plex Sans) hébergées par le service : l'administration n'appelle aucun tiers.
2. Il se pose sur le formulaire rendu au serveur. Le champ de texte reste ce qu'on envoie : jeton,
   version et refus ne changent pas. Sans script, le champ montre le HTML et reste utilisable.
3. L'éditeur charge **la feuille du site** : ce qu'on voit est ce qui paraît.
4. **La charte, et elle seule** : aucune police à choisir, trois couleurs de texte, deux surlignages.
   L'orange du logo donne 2,4:1 sur du blanc : il sert aux filets et au bouton Publier ; le texte
   orange est sa teinte sombre, et le surlignage sa teinte claire. Toute combinaison texte et
   surlignage donne au moins 4,5:1.
5. **Collage depuis Word** : titres, gras, listes imbriquées et tableaux sont repris ; polices,
   tailles et marges tombent. Une image jointe à un document collé est écartée, et l'éditeur le dit.

### 2. Le format et sa garde

1. Le texte est du HTML restreint : `texte_riche.py` énumère balises, attributs et classes. Couleurs,
   tailles et alignements sont des **classes**, jamais des styles.
2. `nh3` (roue binaire figée) assainit **avant** tout enregistrement, aperçu ou réaffichage, quoi que
   le navigateur ait envoyé. Un lien mène à `https://` ou à un chemin du site ; une image ne peut être
   qu'une image de cet article.
3. Limites : 30 000 caractères lus, dix images par article.
4. **La page publique n'exécute aucun script de plus.**

### 3. Les images du texte

1. Table `articles_images`, 2 Mio par image, dans les 200 Mio communs à tous les fichiers ; type lu
   aux premiers octets, même envoi borné que les autres fichiers.
2. Une image n'est publique que si l'article est sorti **et** que son texte la cite. Brouillon,
   programmé, retiré, déposée sans être enregistrée : 404.
3. Une image qui n'est plus citée s'efface un jour après, au prochain passage sur l'article : ce délai
   permet de reprendre une saisie refusée avec ses images. Vingt au plus sont gardées par article.
4. Le texte de remplacement est exigé à la publication, pas à l'enregistrement.

### 4. Les articles déjà écrits

Au démarrage, chaque article sans `texte_html` est converti ; sa version avance. L'ancienne colonne
`texte` **n'est ni modifiée ni effacée** : la migration se rejoue sans effet, et l'original reste.

### 5. Deux politiques dans l'administration

Le script n'est permis que sous `/api/contact/admin/articles/redaction` : `script-src 'self'`, ni
`unsafe-inline` ni `unsafe-eval`. L'ingress `qualitos-site-admin-articles` ne couvre plus que ce
chemin ; la liste, la suppression, les devis et la connexion restent sur l'ingress sans script. Sur
ce chemin, les règles du pare-feu applicatif qui cherchent du HTML ignorent le champ `texte`, et lui
seul.

### 6. « Flash info »

1. Une ligne sous l'en-tête de l'accueil : libellé, titre du dernier article publié, lien, croix.
   Le titre défile de droite à gauche, comme le bandeau d'une chaîne d'information ; il s'arrête sous la
   souris ou au clavier, et reste immobile pour qui a demandé moins de mouvement. Ni image, ni fenêtre.
2. `GET /articles/dernier.json` rend le titre et l'adresse, une minute de cache. Une adresse
   d'article ne contient pas de point : aucun ne peut la prendre.
3. Le titre est inséré comme du texte. La fermeture est retenue dans le navigateur pour cet article ;
   le suivant reparaît. Aucun article ou service en panne : la ligne reste cachée.
4. Sa place est réservée dans la marge haute du bandeau, affichée ou non : la page ne bouge pas.

## Conséquences

- L'administration a désormais des dépendances JavaScript à tenir à jour (`npm audit` dans
  `editeur/`).
- La liste blanche est écrite à deux endroits, l'éditeur et `texte_riche.py` ; c'est le serveur qui
  décide. Une mise en forme ajoutée d'un seul côté disparaît à l'enregistrement.
- Revenir à la version précédente du service laisse les articles déjà convertis dans leur ancien texte ;
  ce qui a été écrit depuis n'y figure pas.
- Le pare-feu refuse un formulaire de plus de 128 Kio (sa valeur par défaut) avant que le service ne
  le voie. Trente mille caractères et vingt tableaux en font 68.

## Vérification

`tests/test_articles_texte_riche.py`, `test_articles_editeur.py`, `test_articles_postgres.py` ;
`npm test` dans `apps/site-contact/editeur` ; rubrique « site : articles » de
`infra/onprem/tests/run-tests.sh`, qui compare les politiques de contenu des ingress.
