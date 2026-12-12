# Projet — à faire relire par un juriste

> **Projet de travail, sans valeur contractuelle en l'état.** Il décrit le
> fonctionnement technique de la licence et ses limites ; la rédaction juridique
> (garanties, responsabilité, droit applicable, juridiction) est à reprendre par
> un juriste.

# Contrat de licence d'utilisateur final — QualitOS sur site

Entre **[éditeur]** (« l'Éditeur ») et **[client]** (« le Licencié »).

## 1. Objet

L'Éditeur concède au Licencié un droit d'utilisation du logiciel QualitOS
installé sur l'infrastructure du Licencié, dans les limites du présent contrat et
du fichier de licence remis.

## 2. Le fichier de licence

- Il fixe : l'identifiant du Licencié, les modules ouverts, le nombre maximal
  d'utilisateurs actifs, la date d'échéance.
- Il est vérifié **hors ligne** par le logiciel, par une double signature de
  l'Éditeur (Ed25519 et ML-DSA-65). Le logiciel n'appelle pas l'Éditeur pour le
  vérifier, et ne lui transmet aucune donnée.
- **À l'échéance**, ou si le fichier est absent ou modifié, le logiciel passe en
  **lecture seule** : les données restent consultables, les
  écritures sont refusées. Aucune donnée n'est effacée.
- Le renouvellement se fait par la remise d'un nouveau fichier.

## 3. Étendue du droit d'utilisation

- Pour les besoins internes du Licencié et de ses entités listées en annexe
  [à compléter].
- Dans la limite des modules et du nombre d'utilisateurs de la licence.
- Sur le nombre d'installations prévu : [une installation de production, une
  installation de test].

## 4. Restrictions

Le Licencié s'interdit, sauf dans les cas permis par la loi :

- de modifier, décompiler ou désassembler le logiciel ;
- de contourner la vérification de la licence ;
- de céder, louer ou mettre le logiciel à disposition de tiers, y compris en
  service hébergé pour d'autres organisations.

## 5. Composants tiers et logiciels libres

Le logiciel contient des composants tiers, dont des logiciels libres, régis par
leurs propres licences. Leur liste figure dans la nomenclature logicielle (SBOM)
de chaque version (`docs/onprem/sbom-et-divulgation-vulnerabilites.md`). Le
présent contrat ne restreint pas les droits que ces licences accordent.

## 6. Données

- Les données saisies appartiennent au Licencié et restent sur son
  infrastructure.
- L'Éditeur n'y a pas d'accès distant. S'il en reçoit pour le support (journaux,
  extraits joints à un ticket), l'accord de traitement des données s'applique
  (`accord-traitement-donnees.md`).

## 7. Mises à jour et support

Ils relèvent du contrat de maintenance et de l'accord de niveau de service
(`docs/onprem/modele-sla.md`), s'ils ont été souscrits.

## 8. Ce que le logiciel sur site ne fournit pas

Pour éviter tout malentendu, le Licencié reconnaît que l'installation sur site :

- ne comporte **pas de haute disponibilité** : une réplique par service ;
- n'ancre pas d'elle-même ses preuves d'intégrité dans un registre externe :
  l'ancrage blockchain passe par un **relevé scellé** que le Licencié exporte et
  que l'Éditeur inscrit au consortium (ADR 0161, branche `feat/onprem-ancrage-blockchain` non encore fusionnée) ;
- fonctionne **sans diffusion d'événements Kafka** ;
- ne sauvegarde pas d'elle-même les pièces jointes hors du serveur sans la copie
  hors serveur configurée par le Licencié (`docs/onprem/plan-reprise-activite.md`).

## 9. Garantie

[À rédiger : garantie de conformité à la documentation pendant [durée], et ses
limites — installation conforme aux prérequis signés, absence de modification du
logiciel.]

## 10. Responsabilité

[À rédiger.]

## 11. Durée et fin

- Durée : celle indiquée dans le fichier de licence, renouvelable.
- À la fin du contrat, le Licencié cesse d'utiliser le logiciel en écriture ; il
  conserve ses données, consultables en lecture seule.

## 12. Droit applicable et juridiction

[À compléter.]

| | Licencié | Éditeur |
| --- | --- | --- |
| Nom, fonction | | |
| Date, signature | | |
