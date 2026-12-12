# Nomenclature logicielle (SBOM) et politique de divulgation des vulnérabilités

> Ce document dit ce que l'éditeur fournit pour connaître les composants de
> chaque version, comment une vulnérabilité se signale, et comment elle est
> traitée. Les champs entre crochets sont à fixer par l'éditeur avant diffusion.

## 1. Ce qui est produit à chaque version

Chaque version publiée passe par la chaîne de publication (`.github/workflows/release.yml`) :

| Élément | Format | Où le trouver |
| --- | --- | --- |
| Nomenclature des services Java (`api-core`, `api-quality-engine`, `api-iot-hub`) | CycloneDX JSON (`bom.json`), produit par `cyclonedx-maven-plugin` | Pièces jointes de la version |
| Nomenclature de chaque image (`api-core`, `api-quality-engine`, `api-iot-hub`, `ai-service`, `web`) | SPDX JSON, produit par Syft | Attestation signée attachée à l'image dans le registre |
| Signature de chaque image | Cosign, signature sans clé (identité OIDC du flux de publication, consignée dans le journal de transparence Rekor) | Registre |
| Analyse de vulnérabilités de chaque image | Trivy | Bloquante : une image qui porte une vulnérabilité **critique ou haute corrigeable** n'est pas publiée |

Vérifier une image et lire sa nomenclature :

```bash
cosign verify \
  --certificate-identity-regexp '.*github.com/.*/qualitos.*' \
  --certificate-oidc-issuer https://token.actions.githubusercontent.com \
  <registre>/<service>@<empreinte>

cosign verify-attestation --type spdxjson \
  --certificate-identity-regexp '.*github.com/.*/qualitos.*' \
  --certificate-oidc-issuer https://token.actions.githubusercontent.com \
  <registre>/<service>@<empreinte>
```

### Limites actuelles

- **Le paquet hors ligne ne contient pas les nomenclatures.** Un site sans
  Internet les reçoit à part, sur demande, avec la version ; les verser au
  dossier de qualification (`qualification-iq-oq-pq.md`, IQ-12).
- Les images tierces de l'installation (PostgreSQL, Keycloak, MinIO, Qdrant,
  Ollama, nginx) ne sont pas reconstruites par l'éditeur : leur nomenclature est
  celle de leur fournisseur. Les versions utilisées sont épinglées dans le
  fichier de versions de l'installation.
- Les vulnérabilités **sans correctif disponible** ne bloquent pas la
  publication ; celles que l'éditeur juge sans effet sont consignées, avec leur
  justification et une date d'échéance, dans le fichier d'exceptions
  (`.trivyignore`).

## 2. Signaler une vulnérabilité

- Adresse : **[adresse de sécurité de l'éditeur]**, chiffrement possible avec la
  clé publique **[empreinte de la clé]**.
- Joindre : la version concernée, le composant, les étapes pour reproduire,
  l'effet constaté. Ne pas joindre de données réelles de client.
- Ne pas tester sur une installation qui n'est pas la vôtre, ni sur la
  plateforme SaaS sans accord écrit.

L'éditeur s'engage, pour un signalement de bonne foi qui respecte ces règles, à
ne pas engager de poursuites contre son auteur.

## 3. Traitement

| Étape | Délai |
| --- | --- |
| Accusé de réception | [3 jours ouvrés] |
| Première évaluation (reproduite ou non, gravité CVSS 3.1) | [10 jours ouvrés] |
| Version corrective — critique | [7 jours calendaires] après confirmation |
| Version corrective — haute | [30 jours calendaires] après confirmation |
| Version corrective — moyenne ou basse | prochaine version planifiée |

L'auteur du signalement est tenu informé à chaque étape.

## 4. Information des clients

- **Avis de sécurité** à chaque version corrective de sécurité : composant,
  versions touchées, gravité, correctif, contournement s'il en existe un.
- Envoyé aux contacts de sécurité que chaque client sur site déclare à
  l'éditeur à la signature du contrat, et publié **[lieu de publication]**.
- Divulgation publique coordonnée : au plus tôt à la publication du correctif,
  au plus tard [90 jours] après le signalement, en accord avec son auteur.
- Une vulnérabilité **activement exploitée** est annoncée aux clients sans
  attendre le correctif, avec un contournement si possible.

## 5. Ce que le client fait de son côté

- Garder à jour la liste de ses contacts de sécurité auprès de l'éditeur.
- Installer les versions correctives dans le délai convenu (`modele-sla.md`).
- Archiver les nomenclatures de chaque version installée.
