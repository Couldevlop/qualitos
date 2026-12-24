# Relevé TLS et en-têtes de sécurité — 2026-12-24

| Élément | Valeur |
| --- | --- |
| Date | 2026-12-24 |
| Mesures | 8.21, 8.24 ; `01-politique-securite.md` §3 |
| Méthode | `curl --tlsv<v> --tls-max <v>` depuis un poste extérieur, puis lecture des en-têtes de la page d'accueil |
| Cibles | Le site de présentation et la préproduction |

## Versions de TLS

| Version | Site | Préproduction |
| --- | --- | --- |
| 1.0 | Refusée | Refusée |
| 1.1 | Refusée | Refusée |
| 1.2 | Acceptée | Acceptée |
| 1.3 | Acceptée | Acceptée |

## En-têtes

| En-tête | Site | Préproduction |
| --- | --- | --- |
| `Strict-Transport-Security` | Un an, sous-domaines compris | Un an, sous-domaines compris |
| `X-Content-Type-Options` | `nosniff` | `nosniff` |
| `X-Frame-Options` | `SAMEORIGIN` | `SAMEORIGIN` |
| `Referrer-Policy` | `strict-origin-when-cross-origin` | `strict-origin-when-cross-origin` |
| `Content-Security-Policy`, scripts | `'self'` | `'self' 'unsafe-inline' 'unsafe-eval'` |

`security.txt` répond 200 sur le site.

## Écarts constatés

- La politique de contenu de la préproduction autorise les scripts en ligne et
  l'évaluation de code (`'unsafe-inline'`, `'unsafe-eval'`).
- Les suites de chiffrement n'ont pas été relevées.
