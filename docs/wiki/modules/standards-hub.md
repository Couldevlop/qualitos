# Module Standards Hub — Référentiel des normes & certification

[← Retour à l'index](../README.md) · Route : **`/standards`** · Menu : *Normes & certification › Standards Hub*

## À quoi sert ce module

Le **Standards Hub** est le référentiel des normes (ISO 9001, ISO 27001, IATF 16949, FDA…) et le
moteur qui transforme une norme en **dossier de certification actionnable**. Pour une norme que
votre organisation décide de viser (une **adoption**), le module gère les exigences, les preuves,
l'alignement, l'audit blanc, la roadmap et la génération de documents.

## Ce que vous y trouvez

- **Catalogue des normes** : parcourir les normes disponibles et leur fiche.
- **Adoptions** : déclarer qu'une norme est visée par votre organisation, puis la piloter.
- **Mes preuves** : rattacher des preuves aux exigences (documents, audits, formations…),
  y téléverser un fichier ou une image, et valider sur place les suggestions de l'IA.
- **Score d'alignement** : voir le taux de couverture par norme / par clause.
- **Audit blanc** : simuler un audit pour identifier les écarts avant l'audit officiel.
- **Roadmap de certification** : suivre les étapes chronologiques jusqu'au certificat.
- **Dossier de certification** : générer le dossier complet (preuves rattachées).
- **Modèles de documents et de processus** : templates prêts à l'emploi, avec une option de
  **brouillon généré par IA** pré-rempli à partir du contexte de l'organisation.
- **Révisions** : suivre les évolutions de la norme.

### Dans quelle langue ?

Le **texte de la norme** (titre, sections, clauses, exigences) est en **anglais** :
c'est la langue dans laquelle une norme ISO est publiée, celle que l'auditeur cite
et que le certificat mentionne. Vous lisez donc l'exigence dans les termes exacts
où elle vous sera opposée, sans retraduction.

Tout le reste reste dans **votre langue** : l'interface, les modèles de documents
(manuel qualité, politique, procédures), les processus types, les dossiers générés
et l'assistance IA. Ce que vous produisez est votre document ; seule la norme citée
est en anglais.

ISO 9001 est la première norme passée en anglais ; les autres suivent par vagues.
Une norme encore affichée en français n'est pas une anomalie.

## Parcours pas à pas

1. **Ouvrir** `/standards` et **parcourir le catalogue**.
2. **Adopter** la norme visée (créer une adoption).
3. **Rattacher des preuves** aux exigences au fil de l'eau (voir *Le parcours d'une preuve*
   ci-dessous).
4. **Consulter le score d'alignement** pour repérer les clauses faibles.
5. **Lancer un audit blanc** pour obtenir la liste des écarts à combler.

### Comment l'audit blanc classe ses écarts

Avec les termes d'un organisme certificateur (ISO/IEC 17021-1, ISO 19011), et non une
échelle maison — « critique » n'existe pas dans le vocabulaire de la certification, et
l'annoncer ferait préparer une réponse à un reproche qui ne viendra jamais :

| Classe | Ce qui la déclenche | Ce qu'elle coûte |
|---|---|---|
| **Non-conformité majeure** | Exigence **obligatoire** non couverte, dont le risque en cas d'absence est élevé ou critique | Elle met en cause l'aptitude du système à atteindre ses résultats : **le certificat est bloqué** jusqu'à sa levée |
| **Non-conformité mineure** | Exigence **obligatoire** non couverte, risque moindre | Manquement isolé : le certificat n'est pas bloqué, mais un **plan d'actions** est attendu |
| **Observation** | Exigence seulement **recommandée** non couverte | Ce n'est pas une non-conformité : une piste d'amélioration |

Le **verdict** suit la même règle : seules les majeures bloquent. « Prêt » demande zéro
majeure et 95 % des exigences obligatoires couvertes ; « quasi prêt », zéro majeure et
80 %.
6. **Suivre la roadmap** étape par étape et mettre à jour l'avancement.
7. **Générer le dossier de certification** quand vous êtes prêt.
8. Le moment venu, **enregistrer la certification** obtenue.

## Auditer votre propre procédure (référentiel interne)

Le catalogue ne contient pas que des normes livrées. Vous pouvez y créer **votre propre
référentiel d'audit** à partir d'une procédure de votre GED, et auditer contre lui exactement
comme contre une ISO.

### Créer le référentiel

1. Dans **Catalogue**, cliquer sur **« Créer depuis une procédure »**.
2. Choisir la procédure source. **Seules les procédures APPROUVÉES apparaissent** : une procédure
   dont aucune version n'est publiée reste un brouillon, et auditer contre un brouillon ne prouve
   rien. Si la liste est vide, publiez d'abord une version dans la GED.
3. Le référentiel reprend le **code**, le **titre** et le **numéro de version** de la procédure.
   Ce numéro est **figé** : la procédure continuera d'évoluer, mais un audit doit rester
   rattachable à la version contre laquelle il a été mené.

Le référentiel naît **vide**. C'est voulu : ses exigences sont celles de votre organisation, et
personne d'autre ne peut les deviner sans risquer d'en inventer.

> Un seul référentiel par procédure. La seconde tentative est refusée — deux référentiels sur le
> même texte donneraient deux scores d'alignement divergents.

### Saisir les exigences

Le badge **« Procédure interne »** distingue vos référentiels des normes livrées, et le filtre
**Afficher** permet de n'afficher que les uns ou les autres.

Ouvrez la fiche (via son adoption) puis l'onglet **Exigences** : les commandes d'ajout, de
modification et de suppression n'apparaissent que sur **vos** référentiels. Une norme livrée
reste en lecture seule — son contenu vient des mises à jour de la plateforme.

La structure suit trois niveaux : **Section → Clause → Exigence**. Un code n'a besoin d'être
unique que **parmi ses voisins immédiats** : deux sections peuvent numéroter leur première clause
de la même façon.

Chaque exigence porte son texte, son **obligation** (MUST / SHOULD / MAY, qui pondère le score de
conformité), la **preuve attendue** et le **risque en cas d'absence**.

> Supprimer une section emporte ses clauses, et une clause ses exigences. L'écran le dit avant
> d'exécuter.

### Auditer contre ce référentiel

Dans un plan d'audit **encore au stade de la préparation** et dont la checklist est **vide** :
bouton **« Générer depuis un référentiel »**. Chaque exigence devient une question, avec sa
référence de clause, sa preuve attendue et son poids.

Les questions sont **copiées**, pas liées : le référentiel pourra évoluer ensuite sans réécrire
un audit déjà mené. C'est ce qui permet de relire, des années plus tard, le rapport tel qu'il a
été produit.

La génération est refusée si la checklist contient déjà des questions (deux jeux mêlés, et plus
personne ne sait lequel fait foi) ou si l'audit a déjà démarré.

### Supprimer un référentiel

Possible tant qu'**aucun projet de conformité ne le suit**. Dès qu'une adoption existe, elle
porte des preuves et un score d'alignement : le référentiel ne peut plus disparaître sous elle.
Retirez d'abord l'adoption.

Les audits déjà menés, eux, ne perdent rien : ils gardent leurs questions et leurs réponses.

## Importer votre propre norme

Réservé à l'**administrateur de votre organisation**. La norme importée n'est visible que de
vous.

1. Dans le catalogue, cliquez sur **Importer une norme**, puis téléchargez le **modèle Excel**.
2. Remplissez la feuille « Norme » (code, nom, version, éditeur) et la feuille « Exigences », une
   ligne par exigence. Gardez les codes au format Texte : en nombre, Excel change 8.10 en 8.1.
3. Choisissez un ou plusieurs classeurs, un par norme. L'aperçu montre ce qui a été lu et les
   erreurs ligne par ligne. Rien n'est encore enregistré.
4. Confirmez que votre organisation a le droit d'utiliser le texte, puis cliquez sur
   **Importer**. La norme rejoint aussitôt « Vos adoptions ».

**L'IA et le texte de la norme.** Par défaut, ce texte n'est pas envoyé à l'IA. Les exigences
proches d'une pièce, l'analyse d'une preuve par l'IA et l'audit blanc IA ne sont alors pas
disponibles pour cette norme ; le score, les preuves et l'analyse d'écarts, eux, fonctionnent. Une seconde case ouvre l'IA si votre droit
couvre cet envoi. Pour changer ce choix, il faut importer la norme de nouveau sous un autre code
([ADR 0182](../../adr/0182-import-d-une-norme-par-client.md)).

## Liens avec les autres modules

- Les preuves proviennent des [audits](audits.md), [documents](../README.md), formations et KPIs.
- Les écarts d'audit blanc se traitent via [CAPA](capa.md).
- Plusieurs normes partagent des clauses communes : une même preuve peut couvrir plusieurs
  référentiels (systèmes de management intégrés).


## Le parcours d'une preuve

Décision : [ADR 0171](../../adr/0171-preuves-deposees-et-analysees-depuis-l-espace-d-une-norme.md).

1. Onglet **Mes preuves** : choisissez l'**exigence à couvrir** et le **type** de preuve.
2. Joignez la **pièce**, quel que soit le type (document, audit, formation…) :
   - **Déjà dans la GED** : sélectionnez le document ;
   - **Téléverser un fichier ou une image** : le fichier entre dans la GED comme
     *enregistrement*, avec un code `PRV-…` et le nom du fichier pour titre, puis il est lié
     à l'exigence. Les contrôles de la GED s'appliquent (types admis, taille, contenu
     conforme à son extension). Déposer un fichier demande le droit d'écrire dans la GED
     (manager qualité, directeur qualité, administrateur) ;
   - ou collez un **lien** vers la pièce.

   Un même fichier ne se lie qu'une fois à une exigence, même déposé de nouveau : l'écran le
   dit et rien n'est ajouté. Il peut prouver d'autres exigences.

   Sans pièce, la preuve est refusée : elle compterait comme prouvée sans rien prouver
   ([ADR 0175](../../adr/0175-une-preuve-porte-une-piece.md)). Dans la liste, le code et le
   titre du document l'ouvrent.

   Si vous joignez la pièce **avant** de choisir l'exigence, l'écran propose les **trois
   exigences les plus proches**, d'après le titre du document et ses premières lignes. C'est
   une ressemblance de texte, pas un verdict : un document sans rapport avec la norme en
   reçoit aussi trois. Cliquez sur la bonne, ou prenez-en une autre dans la liste ; rien n'est
   lié avant le bouton *Lier*. Si le document cite un numéro de clause dans son titre, ou
   l'annonce dans ses premières lignes (« clause 7.2 », « § 8.5.2 »), cette exigence vient en
   premier avec la mention *Clause citée dans le document*. Un titre explicite aide, un nom comme `scan_0042.pdf` non.
   La première recherche peut prendre une quinzaine de secondes
   ([ADR 0181](../../adr/0181-exigences-proposees-au-depot-d-une-preuve.md)).
   **Normes qui partagent cette clause** : dès qu'un document et une exigence sont choisis,
   l'écran liste les autres normes adoptées qui portent la même clause. Cochez celles que la
   pièce doit aussi prouver : elle y est liée en même temps, sans second dépôt. Rien n'est coché
   d'avance. « Équivalence du catalogue » est une correspondance établie ; « Proche selon l'IA,
   à vérifier » compare le texte des exigences, jamais leur numéro, et peut se tromper, surtout
   vers une norme sectorielle ([ADR 0183](../../adr/0183-normes-qui-partagent-une-clause.md)).
3. **Analyser avec l'IA** (preuve **DOCUMENT**, cochée par défaut) : après le rattachement, l'IA cherche les
   clauses d'autres normes adoptées que ce document pourrait couvrir. Quand le catalogue
   désigne une exigence précise (ISO 9001 §8.5.2, par exemple), seule cette exigence est
   visée, puis prouvée si vous acceptez
   ([ADR 0177](../../adr/0177-un-lien-du-catalogue-designe-une-clause-ou-une-exigence.md)). La ligne
   « Analyse IA en cours » se met à jour seule ; le résultat reste affiché.
   Une image ne produit aucune suggestion, le formulaire le signale avant l'envoi.
4. **Suggestions à valider** : elles s'affichent sous le formulaire, avec la clause visée,
   le lien du catalogue et son indice, la confiance de l'IA, le verdict, le pourquoi, le passage cité et ce qui
   manque. Acceptez, acceptez comme partielle ou refusez avec un motif, sur place. Le
   badge de l'onglet compte celles en attente. Toutes restent aussi sur l'écran
   [Suggestions de preuves](standards-suggestions-preuves.md).
5. **Alignement global** : la carte indique le **prouvé** et, à part, ce que les
   suggestions en attente qui visent cette norme ajouteraient (« suggéré en attente :
   +N points »). Une suggestion en attente ne compte jamais dans le prouvé.

## Bonnes pratiques

- **Rattachez les preuves en continu** : un alignement maintenu au fil de l'eau évite le rush avant
  l'audit.
- **Audit blanc avant audit réel** : c'est le meilleur moyen d'éviter les non-conformités majeures.
- **Mutualisez** : exploitez les clauses communes entre normes pour réduire l'effort documentaire.
