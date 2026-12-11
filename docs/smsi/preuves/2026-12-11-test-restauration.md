# Test de restauration — 2026-12-11

- **Objet** : prouver que les sauvegardes quotidiennes de la préproduction se restaurent (mesures ISO 27001:2022 A.8.13, A.5.30).
- **Sauvegarde utilisée** : vidage du 2026-12-11 (PVC `postgres-backups`, nœud k3s Hetzner, Allemagne), fichiers `qualitos_quality.dump` et `qualitos_core.dump` (`pg_dump -Fc`).
- **Méthode** : restauration par `pg_restore --no-owner --no-acl` dans deux bases jetables (`rt_qualitos_quality_20261211`, `rt_qualitos_core_20261211`) créées sur le serveur PostgreSQL de préproduction, sans toucher aux bases en service ; comparaison, table par table, du nombre de lignes avec la base en service ; suppression des bases jetables et des fichiers temporaires.

| Base | Code retour | Erreurs | Tables (service / restaurée) | Lignes (service / restaurée) | Version Flyway (service / restaurée) | Tables qui diffèrent |
|---|---|---|---|---|---|---|
| qualitos_quality | 0 | 0 | 192 / 192 | 2 818 / 2 818 | 191 / 191 | aucune |
| qualitos_core | 0 | 0 | 19 / 19 | 73 / 73 | 14 / 14 | aucune |

- **Résultat** : restauration conforme.
- **Hors périmètre de ce test** : bases `keycloak` et `qualitos_iot` (non rejouées), fichiers MinIO (non sauvegardés à ce jour — risque enregistré), durée de restauration complète d'un service (RTO non mesuré).
- **Limite** : la copie de sauvegarde est sur le même disque que les données (copie hors serveur reportée par décision de la direction).
- **Prochain test** : à planifier (périodicité définie dans la politique de sauvegarde).
