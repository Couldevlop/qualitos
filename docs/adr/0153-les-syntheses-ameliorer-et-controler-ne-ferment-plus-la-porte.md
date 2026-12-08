# ADR 0153 — Les synthèses Améliorer et Contrôler ne ferment plus la porte, et un dossier retrouve son projet

- **Statut** : accepté
- **Date** : 2026-12-08
- **Portée** : `apps/api-quality-engine` (`dmaic/resolution`, `capa`),
  `apps/web` (`features/dmaic`, `features/capa`)
- **Voisins** : ADR 0115 (plusieurs actions depuis la fiche d'un écart),
  ADR 0152 (une seule définition de l'écart derrière un dossier)

## Contexte

Trois corrections demandées sur la fiche de résolution DMAIC, à partir de la
spécification `docs/DMAIC Reporte/DMAIC report.pptx` : rendre facultatives deux
synthèses de phase, redonner de la place aux réponses libres, et pouvoir
remonter d'une action à son projet.

## Décisions

### 1. « Solutions retenues » et « Plan de surveillance » n'empêchent plus d'avancer

La phase **Améliorer** se tient par son **plan d'actions**, qui dit déjà ce qui
doit être fait, par qui et pour quand. Exiger en plus une rédaction libre
faisait recopier le plan en prose : une seconde écriture de la même chose, qui
diverge dès que le plan évolue.

La phase **Contrôler** porte déjà la question « Un plan de surveillance a-t-il
été développé ? ». Un cadre obligatoire par-dessus posait deux fois la même
question au même endroit.

Les deux champs **restent** à la fiche et au rapport : ils ne ferment plus la
porte, c'est tout. C'est le traitement déjà appliqué à « Synthèse des mesures ».

**« Cause racine » et « Action de confinement » ferment toujours.** Ouvrir deux
verrous ne devait pas en ouvrir quatre : une cause racine vide laisserait un
projet se clore sur un diagnostic jamais posé.

Le verrou est **des deux côtés** — serveur et écran. Le relâcher d'un seul aurait
laissé un refus que l'écran n'annonce pas, ou l'inverse.

### 2. Une réponse libre ne tient pas dans la même case qu'un « Oui / Non »

Toutes les questions partageaient une grille : le libellé prenait la place, la
réponse restait bornée à 20 rem et à une ligne de saisie. On rédigeait un
constat dans une fente, en relisant par la poignée de redimensionnement — qui
ne se découvre qu'en la cherchant.

Les lignes à **texte libre** inversent donc le partage : le libellé se resserre,
la réponse prend la moitié de la ligne, sur deux lignes de saisie. Les lignes à
**choix ne bougent pas** : les élargir aurait éloigné les boutons de leur
question. La règle sous 600 px garde le dernier mot.

### 3. Le projet d'origine se désigne par son identifiant, pas par son titre

Une action du plan d'actions ouvre son dossier CAPA avec le **titre** du projet
pour référence — c'est lui qui s'affiche. Mais un titre **se corrige**, et deux
projets peuvent le partager. S'y fier pour retrouver le projet aurait fait
disparaître le renvoi au premier renommage, **sans erreur et sans trace**.

`capa_cases.source_dmaic_project_id` porte donc l'identifiant, posé à
l'ouverture, et `source_ref` garde le titre pour l'affichage. La lecture prend
la clé d'abord, et ne se replie sur le titre que pour les dossiers ouverts avant
la colonne — **et seulement s'il ne désigne qu'un projet**. Deux homonymes ne
donnent **aucun** lien : un renvoi tiré au sort ouvrirait la mauvaise fiche sans
que rien ne le dise.

La clé est contrôlée contre le client du dossier : `findById` ne filtre pas par
client, et sans ce contrôle un identifiant deviné ouvrait le projet d'un autre.

## Conséquences

- Un projet peut être clos avec les deux synthèses vides : le rapport client se
  rend quand même, et un banc le tient.
- La clé ne passe pas par le formulaire d'ouverture : elle vient de l'écran
  d'origine, seul à la connaître, et n'est pas modifiable.
- Les dossiers antérieurs gardent le rapprochement par titre. Aucune reprise de
  données n'est faite : elle supposerait que les titres n'ont pas bougé, ce qui
  est précisément l'hypothèse qu'on abandonne.

## Tests d'invariant

- `ResolutionServiceTest` (34) : les deux synthèses vides ne manquent pas, la
  cause racine et le confinement manquent toujours, et le rapport se rend avec
  les deux cadres vides.
- `CapaServiceTest` (226) : la clé stable prime sur un titre périmé, la clé d'un
  autre client ne donne rien, le repli par titre, l'homonymie et l'absence de
  correspondance ne donnent rien, et un dossier né d'un audit n'interroge rien.
- Front : `capa-detail.fiche.spec.ts` (le lien et son absence),
  `dmaic-resolution.component.spec.ts` (les deux synthèses non signalées).

## Références

CLAUDE.md §18.2 #11 (aucun ajout non demandé), §18.3, §20.
Spécification : `docs/DMAIC Reporte/DMAIC report.pptx`.
