package com.openlab.qualitos.footprint;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Écrit l'empreinte d'un client en JSON : un tableau par table, un objet par
 * ligne, tel que PostgreSQL le rend ({@code row_to_json}) — lisible sans
 * QualitOS, sans schéma à deviner.
 *
 * <p>Les lignes sont lues par paquets ({@link #FETCH_SIZE}) et écrites au fil de
 * l'eau : rien n'est chargé en entier en mémoire. PostgreSQL ne lit par paquets
 * qu'en transaction : l'appelant en ouvre une (en lecture seule).
 */
public final class FootprintExporter {

    static final int FETCH_SIZE = 500;

    /** Reçoit chaque table : un flux où écrire, puis le nombre de lignes écrites. */
    public interface TableSink {
        Writer begin(String table) throws IOException;

        void end(String table, long rows) throws IOException;
    }

    private FootprintExporter() {
    }

    /** Rend, par ordre alphabétique, le nombre de lignes exportées par table. */
    public static Map<String, Long> export(Connection connection, Footprint footprint, String tenantId,
                                           TableSink sink) throws SQLException {
        Map<String, Long> exported = new LinkedHashMap<>();
        for (TableScope scope : footprint.tables()) {
            exported.put(scope.table(), exportTable(connection, scope, tenantId, sink));
        }
        return exported;
    }

    static long exportTable(Connection connection, TableScope scope, String tenantId, TableSink sink)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(scope.selectJsonSql())) {
            ps.setFetchSize(FETCH_SIZE);
            for (int i = 1; i <= scope.parameterCount(); i++) {
                ps.setString(i, tenantId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                Writer out = sink.begin(scope.table());
                long rows = 0;
                out.write("[");
                while (rs.next()) {
                    out.write(rows == 0 ? "\n" : ",\n");
                    out.write(rs.getString(1));
                    rows++;
                }
                out.write(rows == 0 ? "]\n" : "\n]\n");
                out.flush();
                sink.end(scope.table(), rows);
                return rows;
            }
        } catch (IOException e) {
            throw new UncheckedIOException("export de la table " + scope.table() + " interrompu", e);
        }
    }
}
