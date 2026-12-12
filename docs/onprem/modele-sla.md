# Modèle d'accord de niveau de service — QualitOS sur site

> **Modèle à compléter** pour chaque client. Les champs entre crochets sont à
> renseigner ; les engagements chiffrés ne valent qu'une fois signés. Ce modèle
> couvre l'installation **sur site** : l'infrastructure appartient au client et
> est exploitée par lui, ce qui borne ce que l'éditeur peut garantir.

## 1. Parties et périmètre

| | |
| --- | --- |
| Client | [raison sociale, site] |
| Éditeur | [raison sociale de l'éditeur] |
| Intégrateur (s'il y en a un) | [raison sociale] |
| Version couverte | [x.y.z] et les versions publiées pendant la durée du contrat |
| Mode d'installation | [mode léger / mode Kubernetes] |
| Modules couverts | ceux de la licence n° [référence] |

**Hors périmètre** : le matériel, le système d'exploitation, Docker ou
Kubernetes, le réseau, l'annuaire, la messagerie et le stockage du client ; les
modifications faites hors des procédures fournies ; une installation qui ne
respecte pas les prérequis signés (`prerequis-a-signer.md`).

## 2. Ce que l'éditeur ne peut pas garantir sur site

- **La disponibilité du service.** Elle dépend du serveur, du réseau et de
  l'exploitation du client. L'éditeur ne s'engage pas sur un taux de
  disponibilité de l'application installée chez le client. L'objectif de 99,95 %
  de la plateforme SaaS **ne s'applique pas** au mode sur site.
- **La haute disponibilité.** QualitOS sur site tourne avec une réplique par
  service : la panne du serveur interrompt le service jusqu'à sa remise en route
  ou sa restauration (voir `plan-reprise-activite.md`).
- **Les délais de restauration** quand la sauvegarde n'est pas recopiée hors du
  serveur : une perte du disque avec les vidages dessus est une perte de données.

## 3. Ce sur quoi l'éditeur s'engage

### 3.1 Support

| Élément | Engagement |
| --- | --- |
| Canal | [adresse de support / portail] |
| Heures ouvrées | [ex. : du lundi au vendredi, 9 h – 18 h, heure de Paris, hors jours fériés] |
| Langue | français [et anglais] |
| Qui peut ouvrir un ticket | les contacts nommés du client : [noms, au plus N] |

### 3.2 Délais de prise en charge et de contournement

Les délais courent **en heures ouvrées**, à partir de l'accusé de réception du
ticket.

| Gravité | Définition | Prise en charge | Contournement ou correctif |
| --- | --- | --- | --- |
| P1 — bloquant | Plus personne ne se connecte, ou perte ou corruption de données | [4 h] | [2 jours ouvrés] |
| P2 — majeur | Un module entier inutilisable, sans contournement | [1 jour ouvré] | [5 jours ouvrés] |
| P3 — mineur | Une fonction dégradée, un contournement existe | [2 jours ouvrés] | prochaine version corrective |
| P4 — demande | Question, évolution | [5 jours ouvrés] | sans engagement |

Le contournement peut être une procédure, un réglage ou une version corrective.

### 3.3 Vulnérabilités

Voir `sbom-et-divulgation-vulnerabilites.md`. Engagement de publication d'une
version corrective après confirmation d'une vulnérabilité :

| Gravité (CVSS 3.1) | Délai |
| --- | --- |
| Critique (9,0 – 10) | [7 jours calendaires] |
| Haute (7,0 – 8,9) | [30 jours calendaires] |
| Moyenne et basse | prochaine version planifiée |

### 3.4 Versions

- Une version corrective est installable par la procédure de mise à jour
  (`procedure-mise-a-jour.md`), sans perte de données.
- Une version reste supportée [12 mois] après la publication de la suivante.

## 4. Obligations du client

- Respecter les prérequis signés et les garder respectés.
- Exploiter les sauvegardes : vérifier qu'elles sont produites, les recopier hors
  du serveur, et faire le test de restauration trimestriel
  (`docs/runbooks/restauration-sur-site.md`).
- Installer les versions correctives de sécurité dans le délai convenu :
  [30 jours] après leur mise à disposition.
- Fournir à l'éditeur, pour un ticket, les journaux demandés. **L'éditeur n'a
  pas d'accès distant** à l'installation : toute intervention se fait par le
  client, ou par un accès qu'il ouvre lui-même et ferme après (voir `raci.md`).

## 5. Mesure et revue

- Le délai de prise en charge est mesuré par l'horodatage du ticket.
- Revue [trimestrielle] : tickets ouverts, délais tenus, versions installées,
  résultat du dernier test de restauration.

## 6. Pénalités

[À définir avec le juriste du client et celui de l'éditeur. Les pénalités ne
peuvent porter que sur des engagements que l'éditeur maîtrise (§3), pas sur la
disponibilité de l'installation (§2).]

## 7. Signatures

| | Client | Éditeur |
| --- | --- | --- |
| Nom, fonction | | |
| Date | | |
| Signature | | |
