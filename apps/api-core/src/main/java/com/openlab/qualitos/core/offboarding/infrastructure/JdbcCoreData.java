package com.openlab.qualitos.core.offboarding.infrastructure;

import com.openlab.qualitos.footprint.FootprintEraser;
import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;
import com.openlab.qualitos.core.offboarding.application.RemoteServiceException;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;

/** Efface les lignes du client dans api-core, en une transaction, factures et profil de facturation exceptés. */
public class JdbcCoreData implements OffboardingPorts.CoreData {

    private final DataSource dataSource;

    public JdbcCoreData(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Map<String, Long> purge(UUID tenantId) {
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            try {
                Map<String, Long> rows = FootprintEraser.erase(c, CoreFootprint.plan(c), tenantId.toString());
                c.commit();
                return rows;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RemoteServiceException("effacement des données d'api-core impossible : " + e.getMessage(), e);
        }
    }
}
