package com.openlab.qualitos.core.offboarding.infrastructure;

import com.openlab.qualitos.footprint.Footprint;
import com.openlab.qualitos.footprint.FootprintPlanner;
import com.openlab.qualitos.footprint.FootprintRules;
import com.openlab.qualitos.footprint.PostgresCatalogReader;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.Set;

/**
 * L'empreinte d'un client dans la base d'api-core. Conservées (exportées, pas
 * effacées) : les factures et leurs lignes, et le profil de facturation dont
 * le rendu d'une facture a besoin (§ conservation légale, ADR 0163). La fiche
 * {@code tenants} n'a pas de colonne {@code tenant_id} : elle n'est pas dans
 * l'empreinte, elle est exportée à part et conservée, désactivée.
 */
final class CoreFootprint {

    static final Set<String> RETAINED = Set.of("invoices", "invoice_lines", "billing_profiles");

    static final FootprintRules RULES = new FootprintRules(Map.of(), RETAINED, Set.of());

    private CoreFootprint() {
    }

    static Footprint plan(Connection connection) throws SQLException {
        return FootprintPlanner.plan(PostgresCatalogReader.read(connection, "public"), RULES);
    }
}
