package com.openlab.qualitos.footprint;

import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Lit le catalogue d'un schéma PostgreSQL : ses tables (avec le type de leur
 * {@code tenant_id}) et ses clés étrangères.
 *
 * <p>Lu à chaque fois, jamais listé à la main : une table ajoutée par une
 * migration future entre dans l'empreinte sans que personne n'y pense — le même
 * parti que la politique RLS du moteur qualité, qui découvre ses tables de la
 * même façon. Les partitions sont lues par leur table mère : une suppression
 * sur la mère les couvre.
 */
public final class PostgresCatalogReader {

    private static final String TABLES = """
            SELECT c.relname::text,
                   (SELECT format_type(a.atttypid, a.atttypmod)
                      FROM pg_attribute a
                     WHERE a.attrelid = c.oid AND a.attname = 'tenant_id' AND NOT a.attisdropped)
              FROM pg_class c
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = ? AND c.relkind IN ('r', 'p') AND NOT c.relispartition
             ORDER BY 1""";

    private static final String FOREIGN_KEYS = """
            SELECT con.conname::text, ch.relname::text, pa.relname::text, con.confdeltype::text,
                   ARRAY(SELECT a.attname::text
                           FROM unnest(con.conkey) WITH ORDINALITY AS k(attnum, ord)
                           JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = k.attnum
                          ORDER BY k.ord),
                   ARRAY(SELECT a.attname::text
                           FROM unnest(con.confkey) WITH ORDINALITY AS k(attnum, ord)
                           JOIN pg_attribute a ON a.attrelid = con.confrelid AND a.attnum = k.attnum
                          ORDER BY k.ord),
                   NOT EXISTS (SELECT 1
                                 FROM unnest(con.conkey) AS k(attnum)
                                 JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = k.attnum
                                WHERE a.attnotnull)
              FROM pg_constraint con
              JOIN pg_class ch ON ch.oid = con.conrelid
              JOIN pg_class pa ON pa.oid = con.confrelid
              JOIN pg_namespace n ON n.oid = ch.relnamespace
              JOIN pg_namespace pn ON pn.oid = pa.relnamespace
             WHERE con.contype = 'f' AND n.nspname = ? AND pn.nspname = ? AND NOT ch.relispartition
             ORDER BY 2, 1""";

    private PostgresCatalogReader() {
    }

    public static Catalog read(Connection connection, String schema) throws SQLException {
        List<Catalog.Table> tables = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(TABLES)) {
            ps.setString(1, schema);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tables.add(new Catalog.Table(rs.getString(1), rs.getString(2)));
                }
            }
        }
        List<Catalog.ForeignKey> fks = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(FOREIGN_KEYS)) {
            ps.setString(1, schema);
            ps.setString(2, schema);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    fks.add(new Catalog.ForeignKey(rs.getString(1), rs.getString(2), strings(rs.getArray(5)),
                            rs.getString(3), strings(rs.getArray(6)),
                            Catalog.OnDelete.fromPostgresCode(rs.getString(4)), rs.getBoolean(7)));
                }
            }
        }
        return new Catalog(tables, fks);
    }

    private static List<String> strings(Array array) throws SQLException {
        return Arrays.stream((Object[]) array.getArray()).map(String::valueOf).toList();
    }
}
