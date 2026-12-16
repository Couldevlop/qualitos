package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.openlab.qualitos.footprint.FootprintEraser;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.offboarding.application.OffboardingPorts;
import com.openlab.qualitos.quality.offboarding.domain.PurgeReport;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;

/**
 * Efface les lignes d'un client dans la base du moteur, en UNE transaction :
 * l'empreinte générique d'abord (enfants avant parents), puis la piste d'audit
 * par la fonction dédiée {@code audit_guard.erase_tenant_audit_trail} (V192),
 * qui inscrit la levée de la protection avant d'effacer.
 *
 * <p>La transaction s'ouvre SANS client fixé dans la session
 * ({@code app.tenant_id} vide) : les gardes du plan comptent les lignes
 * d'AUTRES clients qui désigneraient encore celles du client effacé par une clé
 * à cascade, et la politique RLS les rendrait invisibles si le client effacé
 * était fixé. Chaque suppression porte sa propre condition sur le client.
 */
public class JdbcTenantDataEraser implements OffboardingPorts.TenantDataEraser {

    private static final String AUDIT_TRAIL =
            "SELECT events_deleted, counters_deleted, receipts_deleted "
                    + "FROM audit_guard.erase_tenant_audit_trail(CAST(? AS uuid), ?)";

    private final DataSource dataSource;

    public JdbcTenantDataEraser(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public OffboardingPorts.DataErasure erase(UUID tenantId, String actor) {
        if (TenantContext.hasTenant()) {
            throw new IllegalStateException("l'effacement ne s'exécute pas sous un client fixé");
        }
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("SELECT set_config('app.tenant_id', '', true)")) {
                    ps.execute();
                }
                Map<String, Long> rows = FootprintEraser.erase(c, QualityEngineFootprint.plan(c), tenantId.toString());
                PurgeReport.AuditTrailErasure trail = eraseAuditTrail(c, tenantId, actor);
                c.commit();
                return new OffboardingPorts.DataErasure(rows, trail);
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("effacement des données du client impossible : " + e.getMessage(), e);
        }
    }

    private static PurgeReport.AuditTrailErasure eraseAuditTrail(Connection c, UUID tenantId, String actor)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(AUDIT_TRAIL)) {
            ps.setString(1, tenantId.toString());
            ps.setString(2, actor == null || actor.isBlank() ? "inconnu" : actor);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new PurgeReport.AuditTrailErasure(rs.getLong(1), rs.getLong(2), rs.getLong(3));
            }
        }
    }
}
