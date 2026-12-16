package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.openlab.qualitos.footprint.Footprint;
import com.openlab.qualitos.footprint.FootprintPlanner;
import com.openlab.qualitos.footprint.FootprintRules;
import com.openlab.qualitos.footprint.PostgresCatalogReader;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.Set;

/**
 * L'empreinte d'un client dans la base du moteur.
 *
 * <ul>
 *   <li>{@code standards} est partagée : seules les normes dont
 *       {@code owner_tenant_id} désigne le client lui appartiennent (ADR 0057).
 *       Les autres tables de référence partagées ({@code standard_*},
 *       {@code industry_packs}, {@code marketplace_packs},
 *       {@code norm_clause_mapping}, {@code authz_role_permissions}) n'ont pas
 *       de colonne client : elles n'entrent dans l'empreinte que par une ligne
 *       parente du client.</li>
 *   <li>La piste d'audit ({@code audit_events}, {@code audit_event_counters},
 *       {@code anchor_receipts}) est exportée, mais effacée à part, par la
 *       fonction {@code audit_guard.erase_tenant_audit_trail} (V192).</li>
 * </ul>
 */
final class QualityEngineFootprint {

    static final Set<String> AUDIT_TRAIL = Set.of("audit_events", "audit_event_counters", "anchor_receipts");

    static final FootprintRules RULES = new FootprintRules(
            Map.of("standards", "owner_tenant_id"), AUDIT_TRAIL, Set.of());

    private QualityEngineFootprint() {
    }

    static Footprint plan(Connection connection) throws SQLException {
        return FootprintPlanner.plan(PostgresCatalogReader.read(connection, "public"), RULES);
    }
}
