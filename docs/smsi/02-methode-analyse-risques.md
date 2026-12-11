# Méthode d'appréciation des risques (clauses 6.1.2 et 8.2)

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-11 | RSSI (à désigner) | Projet — à valider par la direction |

## 1. Principe

Méthode simple, inspirée d'ISO/IEC 27005, adaptée à une petite équipe. Elle
doit donner des résultats **cohérents, valides et comparables** d'une
appréciation à l'autre (exigence 6.1.2 b).

Un risque s'exprime ainsi : **une menace exploite une vulnérabilité d'un actif
et porte atteinte à la confidentialité (C), l'intégrité (I) ou la disponibilité
(D)**.

Intrants :

- inventaire des actifs (§2) ;
- modèles de menace existants : `docs/security/threat-model-ai-service.md`,
  `docs/security/threat-model-connectors.md`, `docs/security/threat-model-iot.md`,
  `docs/security/threat-model-nlq.md` ;
- risques produit et projet : `docs/spec/risks.md` (hors périmètre SSI, mais à
  croiser) ;
- incidents passés racontés par les ADR (par exemple l'OOM du 2026-08-15,
  `docs/adr/0058-exploitation-de-la-production.md`).

## 2. Actifs principaux

| Actif | Propriétaire (rôle) | C | I | D |
| --- | --- | --- | --- | --- |
| Données des clients en base (PostgreSQL) | Responsable technique | 4 | 4 | 3 |
| Pièces jointes et preuves (MinIO) | Responsable technique | 4 | 4 | 3 |
| Piste d'audit (`audit_events`, `platform_audit_events`) | RSSI | 3 | 4 | 3 |
| Identités et secrets (Keycloak, secrets Kubernetes, clé des secrets relisibles) | Responsable technique | 4 | 4 | 4 |
| Sauvegardes | Responsable technique | 4 | 4 | 4 |
| Nœud k3s et accès d'administration | Responsable technique | 4 | 4 | 4 |
| Code source et chaîne CI/CD | Responsable technique | 2 | 4 | 3 |
| Documentation d'exploitation (runbooks) | RSSI | 3 | 2 | 1 |
| Postes de travail de l'équipe | Chaque titulaire | 3 | 3 | 2 |
| Comptes des fournisseurs (GitHub, hébergeur, OVH, fournisseurs d'IA) | Direction | 4 | 4 | 3 |

Inventaire complet avec propriétaires (mesure 5.9) : **à produire**.

## 3. Échelles

### 3.1 Gravité (impact)

| Niveau | Libellé | Exemples |
| --- | --- | --- |
| 1 | Négligeable | Gêne interne, sans effet client |
| 2 | Limitée | Indisponibilité de la préproduction de quelques heures ; donnée interne exposée |
| 3 | Importante | Perte de données de moins de 24 h ; fuite de données d'un client ; manquement contractuel |
| 4 | Critique | Perte définitive de données ; fuite entre clients ; violation à notifier à la CNIL ; atteinte grave à la réputation |

### 3.2 Vraisemblance

| Niveau | Libellé | Repère |
| --- | --- | --- |
| 1 | Improbable | Jamais vu dans le secteur pour une structure comparable |
| 2 | Possible | Déjà vu ailleurs, conditions non réunies ici |
| 3 | Probable | Conditions réunies, ou déjà arrivé une fois ici |
| 4 | Quasi certain | Se produira sans action, ou se produit déjà |

### 3.3 Niveau de risque

**Niveau = gravité × vraisemblance** (1 à 16).

| Niveau | Classe | Traitement attendu |
| --- | --- | --- |
| 1 à 4 | Faible | Acceptable ; revu à l'appréciation annuelle |
| 5 à 8 | Moyen | Plan de traitement sous 6 mois, ou acceptation écrite par la direction |
| 9 à 16 | Élevé | Plan de traitement sous 3 mois ; acceptation seulement par la direction, écrite, datée, avec une date de revue d'au plus 3 mois |

## 4. Critères d'acceptation (clause 6.1.2 a)

- Un risque **faible** est accepté par le RSSI.
- Un risque **moyen ou élevé** ne peut être accepté que par la direction, par
  écrit, avec une date de revue.
- Un risque dont la gravité est **4** n'est jamais accepté sans mesure
  compensatoire décrite.

Ces seuils sont **à valider** par la direction.

## 5. Options de traitement (clause 6.1.3)

Réduire (mesure de l'annexe A, référencée dans la DdA), éviter (renoncer à
l'activité), transférer (hébergeur, assurance, contrat), accepter (critères du
§4).

Pour chaque risque traité : mesure retenue, propriétaire, échéance, niveau
résiduel visé. Le propriétaire du risque approuve le plan et le risque
résiduel (6.1.3 f).

## 6. Fréquence

- Appréciation complète : **une fois par an**.
- Mise à jour : à chaque changement significatif (ouverture d'une production,
  changement d'hébergeur, nouveau sous-traitant, nouvelle surface exposée) et
  après chaque incident.
- Revue des risques acceptés : à leur date de revue.

## 7. Enregistrements

Le registre vit dans `03-registre-risques.md`. Ses versions successives sont
conservées par l'historique git.
