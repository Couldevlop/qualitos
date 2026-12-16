package com.openlab.qualitos.footprint;

import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Ce que le catalogue ne dit pas et qu'un service doit déclarer.
 *
 * @param ownerColumns tables partagées sans {@code tenant_id} dont certaines
 *                     lignes appartiennent à un client par une autre colonne
 *                     (ex. {@code standards.owner_tenant_id}, ADR 0057) : seules
 *                     ces lignes-là entrent dans l'empreinte
 * @param retained     tables exportées mais que le plan générique n'efface pas :
 *                     conservées (factures) ou effacées par un mécanisme dédié
 *                     (piste d'audit). Leurs dépendantes ne sont effacées que
 *                     si elles se rattachent aussi à une table effacée.
 * @param ignored      tables hors empreinte : ni exportées ni effacées, et
 *                     jamais prises comme parent d'une dépendante
 */
public record FootprintRules(Map<String, String> ownerColumns, Set<String> retained, Set<String> ignored) {

    public FootprintRules {
        ownerColumns = Map.copyOf(Objects.requireNonNull(ownerColumns, "ownerColumns"));
        retained = Set.copyOf(Objects.requireNonNull(retained, "retained"));
        ignored = Set.copyOf(Objects.requireNonNull(ignored, "ignored"));
        ownerColumns.forEach((table, column) -> {
            Catalog.requireIdentifier(table);
            Catalog.requireIdentifier(column);
        });
    }

    public static FootprintRules none() {
        return new FootprintRules(Map.of(), Set.of(), Set.of());
    }
}
