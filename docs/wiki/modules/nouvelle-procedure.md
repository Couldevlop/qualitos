# Nouveau processus — Rédiger une procédure avec l'IA

[← Retour à l'index](../README.md) · Route : **`/procedures-ia`** · Menu : *Analyses IA › Nouveau processus*

## À quoi sert cet écran

Il rédige le premier jet d'une **procédure documentée**, prête à être relue, signée puis
versée dans la GED. Vous choisissez des critères dans des listes fermées, l'IA rédige le
document complet : objet, domaine d'application, références, définitions, rôles et
responsabilités, organigramme fonctionnel, diagramme tortue, description du processus en
étapes (avec son logigramme), risques et opportunités, indicateurs, enregistrements,
documents associés, historique des révisions et tableau d'approbation.

L'IA suggère, vous décidez : tout le texte reste modifiable, et rien n'est applicable
avant d'avoir été signé.

## Parcours pas à pas

### 1. Choisir les critères

- **Catégorie** et **sous-catégorie** (par exemple Qualité › Maîtrise des
  non-conformités ; « Autre » si rien ne convient), **type de processus**, **niveau de
  détail** (le nombre d'étapes visé est affiché), **secteur**, **référentiels** cochés,
  **fonction du pilote**.
- Le **rédacteur** se choisit dans l'annuaire, par son nom.
- La **langue de rédaction** : français (par défaut), anglais, espagnol ou allemand. Le
  texte, les titres et les exports PDF et Word sont dans cette langue. Les notes de
  contrôle automatique restent en français.
- Le **contexte** est facultatif : décrivez ce qui est propre à votre organisation.

### 2. Générer

- **Avec l'IA** : la rédaction s'appuie sur les normes adoptées par votre organisation,
  sur des passages de votre GED (versions publiées) et sur une recherche web. Ces sources
  sont **affichées** sous le document. La recherche web n'emploie que les critères des
  listes — jamais votre contexte, ni le nom de votre organisation, ni un extrait de votre
  GED. Une source qui ressemble à une tentative de manipulation de l'IA est écartée, et la
  rédaction se poursuit avec les autres. Un document publié à l'instant dans la GED est
  pris en compte pour les rédactions suivantes.
- La rédaction par l'IA peut prendre plus d'une minute. La fenêtre affiche « Rédaction en
  cours… » puis le document. Vous pouvez la **fermer** pendant ce temps : la rédaction se
  poursuit, et la procédure apparaît dans **Procédures en cours** dès qu'elle est prête.
  Si la fenêtre attend plus de 5 minutes, elle cesse d'attendre et vous le dit ; la
  procédure apparaîtra de même si la rédaction aboutit.
- Une seule rédaction par l'IA à la fois par utilisateur : attendez qu'elle aboutisse
  avant d'en lancer une autre. Le modèle local reste disponible pendant ce temps.
- Si l'IA échoue, le message s'affiche avec **Utiliser le modèle local à la place**.
- **Modèle local** : un document générique est produit sans appel à l'IA, à adapter à la
  main. Il n'existe qu'en français.
- Le document reçoit un code `PR-<catégorie>-NNN` et la version **0.1** (brouillon). Les
  **notes de l'IA** à l'attention du relecteur sont affichées à part ; elles ne figurent
  pas dans le document.

### 3. Relire et modifier

- Cliquez dans un texte pour le modifier. **Modifier avec l'IA** réécrit une section
  selon votre instruction, à la même place. **+ Ajouter une section** propose des
  sections courantes (glossaire, interfaces…) ou une section que vous décrivez ; elle se
  place avant l'historique.
- Si quelqu'un a enregistré la procédure pendant que vous la modifiiez, votre
  enregistrement est refusé : rechargez-la avant de reprendre.
- Toute modification après validation **retire la validation et les signatures** : le
  document repasse en brouillon. Après approbation, elle ouvre la **version suivante**
  (1.1, 1.2…) ; la version approuvée reste dans l'historique.

### 4. Valider, puis faire signer

1. **Valider le brouillon** : il est prêt pour signature.
2. Le **pilote** est le premier signataire, obligatoire. Ajoutez d'autres signataires,
   choisis dans l'annuaire, **obligatoires ou optionnels**. Le rédacteur peut être
   signataire.
3. **Demander les signatures**. Les signataires ne changent plus ensuite, ni après
   l'approbation : pour en changer, demandez une modification.
4. Chaque signataire relit le document, coche la certification, saisit son nom et
   **confirme avec son second facteur**. Sa signature porte l'empreinte du texte qu'il a
   lu : si le document a changé entre-temps, la signature est refusée et il doit relire.
5. Quand le pilote et tous les signataires obligatoires ont signé, la procédure est
   **approuvée** (version 1.0, puis 2.0…). Son empreinte est signée et ancrée : on peut
   prouver plus tard que le texte approuvé n'a pas changé.

À tout moment, **Demander une modification** enregistre votre demande, retire la
validation et les signatures, et passe le document en « Modification demandée ».

### 5. Exporter et verser dans la GED

- **Export Word** et **Export PDF** sont disponibles dès le brouillon ; le nom du fichier
  indique « brouillon » tant que la procédure n'est pas approuvée. Chaque export est
  inscrit au journal d'audit de votre organisation ; il ne modifie pas la procédure.
- **Valider et créer le processus** (procédure approuvée) crée le document de type
  *Procédure* dans la GED, sous le processus documentaire que vous choisissez, avec le
  PDF de la version approuvée. Une version suivante s'ajoute au même document.
- Dans la GED, cette version arrive **approuvée et publiée** : l'approbation recueillie
  ici (signatures, empreinte, sceau, ancrage) est vérifiée par la GED, qui ne redemande
  pas de signatures, y compris si vous avez signé seul. La fiche du document y affiche
  « Approuvée et scellée dans Nouveau processus », avec les signataires et leurs dates,
  l'empreinte SHA-256 et la référence d'ancrage. La version précédente du document passe
  obsolète.
- Si la GED ne peut pas vérifier le sceau, le versement est refusé et rien n'est créé
  dans la GED ; la procédure reste approuvée, non versée.

## Qui peut faire quoi

| Action | Qui |
|---|---|
| Générer, modifier, valider, désigner les signataires, demander les signatures | Responsables de pilotage (droit « modifier les documents ») |
| Consulter, exporter, demander une modification | Tout utilisateur ayant accès aux documents ; sans droit de modification, seulement les procédures qu'il a créées ou qu'il doit signer |
| Signer | Le seul signataire désigné, avec son second facteur |
| Verser dans la GED | Droit « publier les documents » |

## Bonnes pratiques

- Relisez les **notes de l'IA** : ce sont des hypothèses à confirmer.
  Celles qui commencent par « Contrôle automatique : » viennent des vérifications du
  brouillon : référence écartée hors des référentiels cochés, norme non cochée citée
  dans le texte, étape « décision » changée en action ou incohérente, formules des
  indicateurs à valider.
- Vérifiez les références normatives : l'IA ne cite pas de numéro de clause sauf
  certitude, et peut se tromper.
- Les cibles des indicateurs sont **indicatives** : fixez-les selon vos données.
