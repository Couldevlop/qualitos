package com.openlab.qualitos.footprint;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.StringWriter;
import java.io.Writer;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Le catalogue se lit, l'export se lit sans QualitOS, et l'effacement ne touche
 * que le client désigné — sur un vrai PostgreSQL, parce que l'ordre des clés
 * étrangères et le typage des paramètres ne se vérifient qu'avec le vrai
 * serveur.
 */
@Testcontainers(disabledWithoutDocker = true)
class FootprintOnPostgresTest {

    private static final String A = "11111111-1111-1111-1111-111111111111";
    private static final String B = "22222222-2222-2222-2222-222222222222";

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @BeforeAll
    static void schema() throws SQLException {
        POSTGRES.start();
        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute("""
                    CREATE TABLE capa (id uuid PRIMARY KEY, tenant_id uuid NOT NULL, title text);
                    CREATE TABLE capa_action (id uuid PRIMARY KEY,
                        capa_id uuid NOT NULL REFERENCES capa(id) ON DELETE CASCADE, label text);
                    CREATE TABLE capa_action_note (id serial PRIMARY KEY,
                        action_id uuid NOT NULL REFERENCES capa_action(id), body text);
                    CREATE TABLE tree (id uuid PRIMARY KEY, tenant_id varchar(36) NOT NULL,
                        parent_id uuid REFERENCES tree(id) ON DELETE RESTRICT);
                    CREATE TABLE standards (id uuid PRIMARY KEY, owner_tenant_id uuid, code text);
                    CREATE TABLE standard_sections (id uuid PRIMARY KEY,
                        standard_id uuid NOT NULL REFERENCES standards(id) ON DELETE CASCADE);
                    CREATE TABLE cross_ref (id uuid PRIMARY KEY, tenant_id uuid NOT NULL,
                        capa_id uuid REFERENCES capa(id) ON DELETE CASCADE);
                    CREATE TABLE invoices (id uuid PRIMARY KEY, tenant_id uuid NOT NULL, total bigint);
                    CREATE TABLE parted (id int, tenant_id uuid NOT NULL) PARTITION BY RANGE (id);
                    CREATE TABLE parted_1 PARTITION OF parted FOR VALUES FROM (0) TO (100);
                    """);
            for (String t : new String[] {A, B}) {
                String p = t.substring(0, 8);
                st.execute("INSERT INTO capa VALUES ('" + p + "-0000-0000-0000-000000000001', '" + t + "', 'c')");
                st.execute("INSERT INTO capa_action VALUES ('" + p + "-0000-0000-0000-000000000002', '"
                        + p + "-0000-0000-0000-000000000001', 'a')");
                st.execute("INSERT INTO capa_action_note (action_id, body) VALUES ('"
                        + p + "-0000-0000-0000-000000000002', 'n')");
                st.execute("INSERT INTO tree VALUES ('" + p + "-0000-0000-0000-000000000003', '" + t + "', NULL)");
                st.execute("INSERT INTO tree VALUES ('" + p + "-0000-0000-0000-000000000004', '" + t + "', '"
                        + p + "-0000-0000-0000-000000000003')");
                st.execute("INSERT INTO standards VALUES ('" + p + "-0000-0000-0000-000000000005', '" + t + "', 'x')");
                st.execute("INSERT INTO standard_sections VALUES ('" + p + "-0000-0000-0000-000000000006', '"
                        + p + "-0000-0000-0000-000000000005')");
                st.execute("INSERT INTO invoices VALUES ('" + p + "-0000-0000-0000-000000000007', '" + t + "', 10)");
                st.execute("INSERT INTO parted VALUES (" + (t.equals(A) ? 1 : 2) + ", '" + t + "')");
            }
            // Une norme de la plateforme : à personne, donc jamais effacée.
            st.execute("INSERT INTO standards VALUES ('99999999-0000-0000-0000-000000000005', NULL, 'iso')");
            st.execute("INSERT INTO standard_sections VALUES ('99999999-0000-0000-0000-000000000006', "
                    + "'99999999-0000-0000-0000-000000000005')");
        }
    }

    @AfterAll
    static void stop() {
        POSTGRES.stop();
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static Footprint plan(Connection c) throws SQLException {
        Catalog catalog = PostgresCatalogReader.read(c, "public");
        return FootprintPlanner.plan(catalog,
                new FootprintRules(Map.of("standards", "owner_tenant_id"), Set.of("invoices"), Set.of()));
    }

    @Test
    void catalog_reads_tenant_column_types_and_foreign_keys_but_not_partitions() throws SQLException {
        try (Connection c = connect()) {
            Catalog catalog = PostgresCatalogReader.read(c, "public");

            assertThat(catalog.tables()).extracting(Catalog.Table::name).doesNotContain("parted_1")
                    .contains("parted", "capa", "tree");
            assertThat(catalog.tables()).filteredOn(t -> t.name().equals("tree"))
                    .extracting(Catalog.Table::tenantColumnType).containsExactly("character varying(36)");
            assertThat(catalog.foreignKeys()).filteredOn(fk -> fk.child().equals("tree"))
                    .singleElement().satisfies(fk -> {
                        assertThat(fk.selfReference()).isTrue();
                        assertThat(fk.onDelete()).isEqualTo(Catalog.OnDelete.RESTRICT);
                        assertThat(fk.nullable()).isTrue();
                        assertThat(fk.childColumns()).containsExactly("parent_id");
                    });
        }
    }

    @Test
    void export_writes_one_json_array_per_table_with_only_the_tenant_rows() throws SQLException {
        Map<String, String> files = new LinkedHashMap<>();
        Map<String, Long> counts;
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            counts = FootprintExporter.export(c, plan(c), B, new FootprintExporter.TableSink() {
                private StringWriter current;

                @Override
                public Writer begin(String table) {
                    current = new StringWriter();
                    return current;
                }

                @Override
                public void end(String table, long rows) {
                    files.put(table, current.toString());
                }
            });
            c.rollback();
        }

        assertThat(counts).containsEntry("capa", 1L).containsEntry("capa_action_note", 1L)
                .containsEntry("tree", 2L).containsEntry("standards", 1L).containsEntry("standard_sections", 1L)
                .containsEntry("invoices", 1L).containsEntry("parted", 1L);
        assertThat(files.get("capa")).startsWith("[\n{").contains(B).doesNotContain(A).endsWith("}\n]\n");
        assertThat(files.get("standards")).doesNotContain("iso");
    }

    @Test
    void erase_removes_the_tenant_rows_children_first_and_leaves_others_and_retained_tables() throws SQLException {
        Map<String, Long> deleted;
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            deleted = FootprintEraser.erase(c, plan(c), A);
            c.commit();
        }

        assertThat(deleted).containsEntry("capa_action_note", 1L).containsEntry("capa_action", 1L)
                .containsEntry("capa", 1L).containsEntry("tree", 2L).containsEntry("standard_sections", 1L)
                .containsEntry("standards", 1L).containsEntry("parted", 1L).doesNotContainKey("invoices");
        assertThat(deleted.keySet()).containsSubsequence("capa_action_note", "capa_action", "capa");
        try (Connection c = connect()) {
            assertThat(count(c, "SELECT count(*) FROM capa WHERE tenant_id = '" + A + "'")).isZero();
            assertThat(count(c, "SELECT count(*) FROM capa WHERE tenant_id = '" + B + "'")).isEqualTo(1);
            assertThat(count(c, "SELECT count(*) FROM capa_action_note")).isEqualTo(1);
            assertThat(count(c, "SELECT count(*) FROM tree")).isEqualTo(2);
            assertThat(count(c, "SELECT count(*) FROM standards WHERE owner_tenant_id IS NULL")).isEqualTo(1);
            assertThat(count(c, "SELECT count(*) FROM standard_sections")).isEqualTo(2);
            assertThat(count(c, "SELECT count(*) FROM invoices")).isEqualTo(2);
        }
    }

    @Test
    void erase_stops_when_another_tenant_row_would_be_carried_away_by_a_cascade() throws SQLException {
        String c3 = "33333333-3333-3333-3333-333333333333";
        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute("INSERT INTO capa VALUES ('33333333-0000-0000-0000-000000000001', '" + c3 + "', 'c')");
            st.execute("INSERT INTO cross_ref VALUES ('33333333-0000-0000-0000-000000000009', '" + B
                    + "', '33333333-0000-0000-0000-000000000001')");
        }
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            Footprint footprint = plan(c);
            assertThatThrownBy(() -> FootprintEraser.erase(c, footprint, c3))
                    .isInstanceOf(FootprintException.class)
                    .hasMessageContaining("cross_ref").hasMessageContaining("capa");
            c.rollback();
        }
        try (Connection c = connect()) {
            assertThat(count(c, "SELECT count(*) FROM cross_ref WHERE tenant_id = '" + B + "'")).isEqualTo(1);
            assertThat(count(c, "SELECT count(*) FROM capa WHERE tenant_id = '" + c3 + "'")).isEqualTo(1);
        }
    }

    private static long count(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
