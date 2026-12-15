package com.openlab.qualitos.footprint;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Efface l'empreinte d'un client, table par table, dans l'ordre du plan.
 *
 * <p>L'appelant tient la transaction : tout passe ou rien ne passe. Les clés à
 * dénouer sont remises à NULL d'abord, toutes ; leur condition ne dépend que de
 * la colonne client de leur table (ou de ses parents), jamais de la clé qu'on
 * remet à NULL, si bien que l'ordre entre elles est indifférent.
 */
public final class FootprintEraser {

    private FootprintEraser() {
    }

    /** Rend, dans l'ordre d'effacement, le nombre de lignes effacées par table. */
    public static Map<String, Long> erase(Connection connection, Footprint footprint, String tenantId)
            throws SQLException {
        for (TableScope scope : footprint.erasureOrder()) {
            for (Catalog.ForeignKey fk : scope.preNulls()) {
                execute(connection, scope.preNullSql(fk), scope.parameterCount(), tenantId);
            }
        }
        Map<String, Long> deleted = new LinkedHashMap<>();
        for (TableScope scope : footprint.erasureOrder()) {
            deleted.put(scope.table(), execute(connection, scope.deleteSql(), scope.parameterCount(), tenantId));
        }
        return deleted;
    }

    static long execute(Connection connection, String sql, int parameters, String tenantId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 1; i <= parameters; i++) {
                ps.setString(i, tenantId);
            }
            return ps.executeLargeUpdate();
        }
    }
}
