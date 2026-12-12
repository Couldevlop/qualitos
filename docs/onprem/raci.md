# RACI d'une installation sur site

> R = réalise, A = approuve (un seul par ligne), C = consulté, I = informé.
> « Client » = la DSI du client ; « Métier » = le responsable qualité du client ;
> « Éditeur » = l'équipe QualitOS ; « Intégrateur » = le partenaire qui installe,
> s'il y en a un (sinon l'éditeur tient ses lignes).

| Activité | Client (DSI) | Métier | Éditeur | Intégrateur |
| --- | --- | --- | --- | --- |
| Fournir le serveur ou le cluster, le DNS, le certificat | **R/A** | I | C | C |
| Signer la liste des prérequis | **R/A** | I | C | C |
| Émettre la licence | I | I | **R/A** | I |
| Fournir le paquet hors ligne signé | I | | **R/A** | I |
| Installer (`verifier`, `installer`) | C | I | C | **R** (A : Client) |
| Relier l'annuaire de l'entreprise | **A** | I | C | **R** |
| Régler l'organisation dans l'application (équipe, rôles, circuits) | C | **R/A** | C | C |
| Qualification d'installation (IQ) | C | I | C | **R** (A : Client) |
| Qualification opérationnelle (OQ) | C | **A** | C | **R** |
| Qualification de performance (PQ) | I | **R/A** | C | C |
| Surveiller le serveur (disque, mémoire, disponibilité) | **R/A** | I | I | |
| Vérifier les vidages quotidiens et les recopier hors du serveur | **R/A** | I | C | |
| Test de restauration trimestriel | **R/A** | I | C | C |
| Restaurer après incident | **R/A** | I | C | C |
| Renouveler la licence | C | I | **R/A** | |
| Publier une version, ses notes et son SBOM | I | I | **R/A** | I |
| Décider d'une mise à jour | **A** | C | C | C |
| Mettre à jour (`installer` avec la nouvelle version) | **R/A** | I | C | C |
| Qualifier la mise à jour (OQ de non-régression) | C | **A** | C | **R** |
| Appliquer les correctifs du système, de Docker, de Kubernetes | **R/A** | | I | |
| Signaler une vulnérabilité de QualitOS | I | | **R/A** | I |
| Gérer les comptes et les rôles des utilisateurs | C | **R/A** | | |
| Ouvrir un accès ponctuel au support de l'éditeur, puis le fermer (sur site, pas de session déléguée ni d'accès distant permanent) | **R/A** | C | C | |
| Ouvrir un ticket de support | **R** | **R** | **A** (traitement) | I |
