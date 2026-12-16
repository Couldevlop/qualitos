package com.openlab.qualitos.core.offboarding.infrastructure;

import com.openlab.qualitos.core.identity.IdentityProvider;
import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Les comptes Keycloak du client, listés depuis {@code app_users} (lu avant
 * l'effacement d'api-core, qui supprime ces lignes). Les comptes des cabinets
 * partenaires ne sont pas des comptes du client : leurs engagements auprès de
 * lui sont effacés avec les données d'api-core, leurs comptes restent.
 */
public class IdentityAccounts implements OffboardingPorts.Accounts {

    private final DataSource dataSource;
    private final IdentityProvider identity;

    public IdentityAccounts(DataSource dataSource, IdentityProvider identity) {
        this.dataSource = dataSource;
        this.identity = identity;
    }

    List<String> accountsOf(UUID tenantId) {
        List<String> ids = new ArrayList<>();
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT keycloak_id FROM app_users WHERE tenant_id = CAST(? AS uuid) ORDER BY keycloak_id")) {
            ps.setString(1, tenantId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getString(1));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("liste des comptes du client illisible : " + e.getMessage(), e);
        }
        return ids;
    }

    @Override
    public int freeze(UUID tenantId) {
        List<String> ids = accountsOf(tenantId);
        for (String id : ids) {
            identity.setEnabled(id, false);
            identity.logout(id);
        }
        return ids.size();
    }

    @Override
    public OffboardingPorts.AccountsErasure erase(UUID tenantId) {
        long deleted = 0;
        long absent = 0;
        for (String id : accountsOf(tenantId)) {
            if (identity.erase(id)) {
                deleted++;
            } else {
                absent++;
            }
        }
        return new OffboardingPorts.AccountsErasure(deleted, absent);
    }
}
