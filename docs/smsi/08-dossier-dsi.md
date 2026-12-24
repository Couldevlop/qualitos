# Documents à remettre à la DSI d'un client

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-24 | RSSI (à désigner) | Projet — à valider par la direction |

Ce document dit quoi remettre à la DSI d'un client, à quel moment, et ce qui
manque avant de pouvoir le faire. Il ne recopie aucun document : il y renvoie.

**États** : *remettable* (relu, sans champ vide) · *à compléter* (champs entre
crochets ou réserves à lever) · *à produire* (n'existe pas).

Aucun document de ce dossier ni de `docs/contrats/` n'est approuvé par la
direction à ce jour : « remettable » porte sur le contenu, pas sur l'approbation.

## 1. Avant la signature — tous les clients

| Document | Répond à | État | Ce qui manque |
| --- | --- | --- | --- |
| [Réponses aux questionnaires sécurité](07-faq-questionnaires-dsi.md) | Hébergement, isolation, chiffrement, sauvegardes, IA, certifications | À compléter | Retirer les renvois aux risques internes (`R-xx`) dans l'exemplaire remis ; centre de données exact |
| [Politique de sécurité](01-politique-securite.md) | « Avez-vous une politique de sécurité ? » | À compléter | Approbation signée ; rôles désignés |
| [Fournisseurs et sous-traitants ultérieurs](05-sous-traitants.md) | Qui traite nos données, où | À compléter | Accords signés et localisations à confirmer |
| [Accord de traitement des données](../contrats/accord-traitement-donnees.md) | RGPD, article 28 | À compléter | Relecture par un juriste ; champs entre crochets |
| Attestation de sécurité de l'hébergeur | Sécurité physique, certification de l'hébergeur | À produire | À demander à Hetzner |
| Rapport de test d'intrusion externe (synthèse) | Preuve indépendante de l'isolation | À produire | Test à commander |
| Attestation d'assurance de l'éditeur | Responsabilité civile professionnelle | À produire | Rien dans le dépôt ne dit si une police existe |

## 2. Client hébergé (SaaS)

| Document | Répond à | État | Ce qui manque |
| --- | --- | --- | --- |
| [Architecture](../wiki/technique/architecture.md), [données et isolation](../wiki/technique/donnees-et-multi-tenancy.md), [sécurité](../wiki/technique/securite.md) | Schéma d'architecture, séparation des clients | À compléter | Écrits pour l'équipe : en tirer un exemplaire client |
| Engagement de service (SLA) du SaaS | Disponibilité, support, délais | À produire | Seul existe le modèle pour l'installation sur site |
| Plan de reprise du SaaS | RTO, RPO | À produire | Seul existe le plan pour l'installation sur site |
| [Plan de réponse aux incidents](06-plan-reponse-incidents.md) | Notification d'une violation | À compléter | Validation du délai de 24 h ; contacts |
| Procédure de fin de contrat | Réversibilité, effacement | À produire | Le mécanisme est décrit par l'[ADR 0163](../adr/0163-fin-de-contrat-export-complet-puis-effacement-certifie.md) : en tirer une page client |
| [Raccordement à l'annuaire](../runbooks/keycloak-spi-ldap.md) | LDAP, OIDC | À compléter | Écrit pour l'équipe : en tirer un exemplaire client |

## 3. Client qui installe chez lui

| Document | Moment | État | Ce qui manque |
| --- | --- | --- | --- |
| [Architecture et dimensionnement](../onprem/architecture-et-dimensionnement.md) | Étude | Remettable | Valeurs de départ, à mesurer par l'installation à blanc |
| [Prérequis à signer](../onprem/prerequis-a-signer.md) | Avant la date d'installation | Remettable | — |
| [RACI](../onprem/raci.md) | Avant la date d'installation | Remettable | — |
| [Guide de durcissement](../onprem/guide-durcissement.md) | Installation | Remettable | — |
| [Contrat de licence](../contrats/contrat-licence-utilisateur-final.md) | Signature | À compléter | Relecture par un juriste ; champs entre crochets |
| [Accord de niveau de service](../onprem/modele-sla.md) | Signature | À compléter | Modèle : champs propres à chaque client |
| [SBOM et divulgation des vulnérabilités](../onprem/sbom-et-divulgation-vulnerabilites.md) | Chaque version | À compléter | Adresse, clé et délais à fixer |
| [Qualification IQ / OQ / PQ](../onprem/qualification-iq-oq-pq.md) | Recette | À compléter | Modèle : se remplit sur l'installation réelle |
| [Plan de reprise d'activité](../onprem/plan-reprise-activite.md) | Mise en service | À compléter | Durée de restauration à mesurer ; noms du site |
| [Procédure de mise à jour](../onprem/procedure-mise-a-jour.md) | Exploitation | À compléter | Durée d'interruption à mesurer |

## 4. À ne pas remettre

| Document | Pourquoi |
| --- | --- |
| [Registre des risques](03-registre-risques.md) | Décrit des faiblesses ouvertes. À lire sur place, sous accord de confidentialité |
| [Déclaration d'applicabilité](04-declaration-applicabilite.md) | Remise sous accord de confidentialité, une fois approuvée |
| `docs/runbooks/` | Mode opératoire de l'éditeur |
| [Clause cadre partenaire](../contrats/clause-cadre-partenaire.md) | Concerne les cabinets partenaires, pas les clients |

Le dépôt est public : ces documents se lisent déjà en ligne tant que la direction
n'a pas tranché (R-04 dans `03-registre-risques.md`).

## 5. Pour envoyer un premier dossier

1. Désigner le RSSI et le référent données, et approuver la politique.
2. Faire relire les deux contrats par un juriste.
3. Demander l'attestation de l'hébergeur et le nom du centre de données.
4. Fixer l'adresse, la clé et les délais de traitement des vulnérabilités.
5. Écrire l'engagement de service et le plan de reprise du SaaS.
