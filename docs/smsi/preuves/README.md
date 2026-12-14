# Preuves du SMSI

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-11 | RSSI (à désigner) | Projet — à valider par la direction |

Ce dossier conserve les **enregistrements** du SMSI : ce qui prouve qu'une
mesure a été exécutée, pas ce qu'elle prévoit.

| Type d'enregistrement | Politique ou mesure | Nommage |
| --- | --- | --- |
| Compte rendu de test de restauration | `01-politique-securite.md` §4, mesure 8.13 | `AAAA-MM-JJ-test-restauration.md` |
| Revue des comptes et des droits | `01-politique-securite.md` §2, mesure 5.18 | `AAAA-MM-JJ-revue-acces.md` |
| Fiche d'incident ou d'exercice | `06-plan-reponse-incidents.md`, mesures 5.24 à 5.27 | `AAAA-MM-JJ-INC-AAAA-NN.md` |
| Revue d'une exception de vulnérabilité | `01-politique-securite.md` §5, mesure 8.8 | `AAAA-MM-JJ-revue-exception-<CVE>.md` |
| Attestations et accords des fournisseurs (référence, pas le document s'il est confidentiel) | `05-sous-traitants.md` | `AAAA-MM-JJ-<fournisseur>.md` |

## Contenu minimal d'un compte rendu de test de restauration

- date, auteur, environnement ;
- vidage restauré (date du vidage, base) et base cible jetable ;
- commandes jouées, durée de la restauration ;
- contrôles de cohérence effectués et leur résultat ;
- écarts constatés et actions ouvertes ;
- suppression de la base jetable.

Le dépôt étant public, un enregistrement ne contient ni secret, ni adresse
d'hôte, ni donnée de client.
