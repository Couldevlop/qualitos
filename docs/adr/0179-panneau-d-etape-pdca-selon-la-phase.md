# ADR 0179 — Une étape PDCA consigne ce que sa phase attend, et porte jusqu'à cinq documents

- **Statut** : Accepté
- **Date** : 2026-12-27
- **Portée** : module PDCA (`/pdca/:id`)
- **Remplace** : la décision 2 de l'[ADR 0061](./0061-preuve-documentaire-par-etape-pdca.md) (une pièce par étape). Ses autres décisions restent.

## Contexte

Une étape PDCA ne portait qu'un titre, une description, une échéance et un
statut, les mêmes pour les quatre phases. Aucun écran ne permettait de changer ce
statut, alors que le moteur refuse d'avancer un cycle dont une étape de la phase
en cours n'est pas terminée. La maquette fournie demande un panneau par phase,
avec plusieurs documents.

## Décisions

### 1. Des champs typés par phase, sur l'étape

PLAN : cause principale, commentaires. DO : action réalisée, date de mise en
place. CHECK : départ, cible, valeur mesurée, unité, commentaires. ACT : décision
(`STANDARDIZE`, `ADJUST`, `ABANDON`), suite à donner. Ces colonnes de `pdca_steps`
sont toutes facultatives. Un champ d'une autre phase est refusé (400), et la phase
d'une étape ne change pas.

### 2. Le résultat se calcule, il ne se saisit pas

`result` est rendu en lecture, pour CHECK seulement. Le sens se déduit du départ et
de la cible : cible plus basse, il faut l'atteindre ou passer dessous ; cible plus
haute, l'atteindre ou la dépasser ; cible égale au départ, y être exactement. Une
valeur manquante donne `PENDING`. Une mesure de plus de quatre décimales est
refusée : l'arrondir pourrait lui faire passer la cible.

### 3. `PUT` remplace la saisie du panneau, `PATCH` ne change pas

`PATCH` ignore les champs nuls : il ne sait pas effacer. `PUT
/api/v1/pdca/cycles/{id}/steps/{stepId}` remplace statut, responsable, échéance et
champs de phase ; un champ absent ou nul est effacé. Le statut est obligatoire. Le
titre et la description ne sont pas saisis dans le panneau : `PUT` les laisse
intacts, faute de quoi le premier enregistrement effacerait la description des
étapes existantes. Un cycle terminé ou annulé refuse la saisie (409).

### 4. Cinq documents par étape, et des écritures l'une après l'autre

La contrainte `UNIQUE (step_id)` disparaît. Compter puis insérer ne tient pas
devant deux dépôts simultanés. Toute écriture retient donc la ligne du cycle
jusqu'à la fin de sa transaction : les plafonds se comptent juste, et un cycle ne
peut pas avancer pendant qu'on rouvre une de ses étapes. Les plafonds de taille (10 Mo par pièce, 25 Mo par cycle) restent.

### 5. Le module passe en quatre couches

`pdca` était un paquet plat. Les règles sont sur l'agrégat `PdcaCycle`, le client
et l'heure entrent par des ports (CLAUDE.md §18.3).

## Conséquences

- Migration `V206__pdca_panneau_d_etape.sql`, sans reprise de données : les étapes
  existantes et leur pièce se relisent telles quelles.
- Deux personnes qui ouvrent le même panneau : le dernier enregistrement
  l'emporte, sans avertir. Le détecter demanderait de versionner l'étape.
- `POST` et `PATCH` acceptent toujours d'écrire sur un cycle clos, comme avant.

## Alternatives écartées

- **Des rubriques libres dans la description** : rien n'y serait calculable.
- **Une table par phase** : quatre jointures pour dix colonnes facultatives.
