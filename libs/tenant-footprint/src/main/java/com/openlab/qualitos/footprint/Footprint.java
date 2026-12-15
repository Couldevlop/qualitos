package com.openlab.qualitos.footprint;

import java.util.List;
import java.util.Optional;

/**
 * L'empreinte d'un client dans une base.
 *
 * @param tables       toutes les tables de l'empreinte, par ordre alphabétique :
 *                     c'est ce qu'on exporte
 * @param erasureOrder les tables que le plan générique efface, enfants avant
 *                     parents : c'est l'ordre des suppressions
 */
public record Footprint(List<TableScope> tables, List<TableScope> erasureOrder) {

    public Footprint {
        tables = List.copyOf(tables);
        erasureOrder = List.copyOf(erasureOrder);
    }

    public Optional<TableScope> table(String name) {
        return tables.stream().filter(t -> t.table().equals(name)).findFirst();
    }
}
