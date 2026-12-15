package com.openlab.qualitos.footprint;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FootprintPlannerTest {

    private static Catalog.Table tenant(String name) {
        return new Catalog.Table(name, "uuid");
    }

    private static Catalog.Table plain(String name) {
        return new Catalog.Table(name, null);
    }

    private static Catalog.ForeignKey fk(String child, String column, String parent, Catalog.OnDelete action,
                                         boolean nullable) {
        return new Catalog.ForeignKey("fk_" + child + "_" + column, child, List.of(column), parent, List.of("id"),
                action, nullable);
    }

    private static List<String> names(List<TableScope> scopes) {
        return scopes.stream().map(TableScope::table).toList();
    }

    @Test
    void tables_with_tenant_column_are_matched_on_it_with_the_type_of_the_column() {
        Catalog catalog = new Catalog(List.of(tenant("capa"), new Catalog.Table("legacy", "character varying(36)"),
                new Catalog.Table("odd", "bigint"), plain("unrelated")), List.of());

        Footprint footprint = FootprintPlanner.plan(catalog, FootprintRules.none());

        assertThat(names(footprint.tables())).containsExactly("capa", "legacy", "odd");
        assertThat(footprint.table("capa").orElseThrow().predicate()).isEqualTo("f0.\"tenant_id\" = CAST(? AS uuid)");
        assertThat(footprint.table("legacy").orElseThrow().predicate()).isEqualTo("f0.\"tenant_id\" = ?");
        assertThat(footprint.table("odd").orElseThrow().predicate()).isEqualTo("f0.\"tenant_id\"::text = ?");
        assertThat(footprint.table("capa").orElseThrow().reach()).isEqualTo(TableScope.Reach.TENANT_COLUMN);
        assertThat(footprint.table("unrelated")).isEmpty();
    }

    @Test
    void children_without_tenant_column_follow_their_parent_level_by_level() {
        Catalog catalog = new Catalog(List.of(tenant("capa"), plain("capa_action"), plain("capa_action_note")),
                List.of(fk("capa_action", "capa_id", "capa", Catalog.OnDelete.CASCADE, false),
                        fk("capa_action_note", "action_id", "capa_action", Catalog.OnDelete.NO_ACTION, false)));

        Footprint footprint = FootprintPlanner.plan(catalog, FootprintRules.none());

        TableScope note = footprint.table("capa_action_note").orElseThrow();
        assertThat(note.reach()).isEqualTo(TableScope.Reach.PARENT);
        assertThat(note.parameterCount()).isEqualTo(1);
        assertThat(note.predicate()).isEqualTo(
                "(f0.\"action_id\" IN (SELECT f1.\"id\" FROM \"capa_action\" f1 WHERE "
                        + "(f1.\"capa_id\" IN (SELECT f2.\"id\" FROM \"capa\" f2 WHERE "
                        + "f2.\"tenant_id\" = CAST(? AS uuid)))))");
        assertThat(names(footprint.erasureOrder())).containsExactly("capa_action_note", "capa_action", "capa");
    }

    @Test
    void a_child_reached_by_two_parents_keeps_both_paths_and_the_composite_key_is_compared_as_a_row() {
        Catalog.ForeignKey composite = new Catalog.ForeignKey("fk_link_pair", "link", List.of("a", "b"),
                "pair", List.of("x", "y"), Catalog.OnDelete.NO_ACTION, false);
        Catalog catalog = new Catalog(List.of(tenant("doc"), tenant("pair"), plain("link")),
                List.of(composite, fk("link", "doc_id", "doc", Catalog.OnDelete.CASCADE, true)));

        TableScope link = FootprintPlanner.plan(catalog, FootprintRules.none()).table("link").orElseThrow();

        assertThat(link.parameterCount()).isEqualTo(2);
        assertThat(link.predicate()).startsWith("((f0.\"doc_id\" IN (SELECT f1.\"id\" FROM \"doc\" f1")
                .contains(" OR ((f0.\"a\", f0.\"b\") IN (SELECT f1.\"x\", f1.\"y\" FROM \"pair\" f1");
    }

    @Test
    void a_shared_table_only_enters_through_its_owner_column_and_its_children_follow() {
        Catalog catalog = new Catalog(List.of(plain("standards"), plain("standard_sections"), plain("industry_packs")),
                List.of(fk("standard_sections", "standard_id", "standards", Catalog.OnDelete.CASCADE, false)));
        FootprintRules rules = new FootprintRules(Map.of("standards", "owner_tenant_id"), Set.of(), Set.of());

        Footprint footprint = FootprintPlanner.plan(catalog, rules);

        assertThat(footprint.table("standards").orElseThrow().predicate())
                .isEqualTo("f0.\"owner_tenant_id\"::text = ?");
        assertThat(footprint.table("standards").orElseThrow().reach()).isEqualTo(TableScope.Reach.OWNER_COLUMN);
        assertThat(footprint.table("standard_sections").orElseThrow().predicate())
                .contains("FROM \"standards\" f1 WHERE f1.\"owner_tenant_id\"::text = ?");
        assertThat(footprint.table("industry_packs")).isEmpty();
        assertThat(names(footprint.erasureOrder())).containsExactly("standard_sections", "standards");
    }

    @Test
    void retained_tables_are_exported_not_erased_and_so_are_children_reached_only_through_them() {
        Catalog catalog = new Catalog(List.of(tenant("invoices"), plain("invoice_lines"), tenant("users")),
                List.of(fk("invoice_lines", "invoice_id", "invoices", Catalog.OnDelete.CASCADE, false)));
        FootprintRules rules = new FootprintRules(Map.of(), Set.of("invoices"), Set.of());

        Footprint footprint = FootprintPlanner.plan(catalog, rules);

        assertThat(names(footprint.tables())).containsExactly("invoice_lines", "invoices", "users");
        assertThat(footprint.table("invoice_lines").orElseThrow().retained()).isTrue();
        assertThat(names(footprint.erasureOrder())).containsExactly("users");
    }

    @Test
    void a_dependent_declared_retained_under_a_retained_parent_stays_out_of_the_erasure() {
        Catalog catalog = new Catalog(List.of(tenant("a"), plain("b"), tenant("c")),
                List.of(fk("b", "a_id", "a", Catalog.OnDelete.CASCADE, false)));

        Footprint footprint = FootprintPlanner.plan(catalog,
                new FootprintRules(Map.of(), Set.of("a", "b"), Set.of()));

        assertThat(footprint.table("b").orElseThrow().retained()).isTrue();
        assertThat(names(footprint.erasureOrder())).containsExactly("c");
    }

    @Test
    void a_retained_table_pointing_at_an_erased_one_is_refused() {
        Catalog catalog = new Catalog(List.of(tenant("invoices"), tenant("profiles")),
                List.of(fk("invoices", "profile_id", "profiles", Catalog.OnDelete.NO_ACTION, false)));

        assertThatThrownBy(() -> FootprintPlanner.plan(catalog,
                new FootprintRules(Map.of(), Set.of("invoices"), Set.of())))
                .isInstanceOf(FootprintException.class)
                .hasMessageContaining("invoices").hasMessageContaining("profiles");
    }

    @Test
    void ignored_tables_are_left_out_and_never_used_as_parents() {
        Catalog catalog = new Catalog(List.of(tenant("jobs"), plain("job_steps"), tenant("capa")),
                List.of(fk("job_steps", "job_id", "jobs", Catalog.OnDelete.CASCADE, false)));

        Footprint footprint = FootprintPlanner.plan(catalog,
                new FootprintRules(Map.of(), Set.of(), Set.of("jobs")));

        assertThat(names(footprint.tables())).containsExactly("capa");
    }

    @Test
    void an_ignored_table_following_an_erased_one_by_cascade_or_set_null_is_refused() {
        for (Catalog.OnDelete action : List.of(Catalog.OnDelete.CASCADE, Catalog.OnDelete.SET_NULL,
                Catalog.OnDelete.SET_DEFAULT)) {
            Catalog catalog = new Catalog(List.of(tenant("capa"), plain("platform_log")),
                    List.of(fk("platform_log", "capa_id", "capa", action, true)));

            assertThatThrownBy(() -> FootprintPlanner.plan(catalog,
                    new FootprintRules(Map.of(), Set.of(), Set.of("platform_log"))))
                    .isInstanceOf(FootprintException.class)
                    .hasMessageContaining("platform_log").hasMessageContaining("capa");
        }
    }

    @Test
    void an_ignored_table_following_an_erased_one_without_effect_is_left_to_the_database() {
        Catalog catalog = new Catalog(List.of(tenant("capa"), plain("platform_log")),
                List.of(fk("platform_log", "capa_id", "capa", Catalog.OnDelete.NO_ACTION, true)));

        Footprint footprint = FootprintPlanner.plan(catalog,
                new FootprintRules(Map.of(), Set.of(), Set.of("platform_log")));

        assertThat(names(footprint.erasureOrder())).containsExactly("capa");
        assertThat(footprint.table("capa").orElseThrow().guards()).isEmpty();
    }

    @Test
    void a_cascade_from_a_child_with_its_own_tenant_column_is_guarded_at_erase_time() {
        Catalog catalog = new Catalog(List.of(tenant("capa"), tenant("evidence")),
                List.of(fk("evidence", "capa_id", "capa", Catalog.OnDelete.CASCADE, false)));

        TableScope capa = FootprintPlanner.plan(catalog, FootprintRules.none()).table("capa").orElseThrow();

        assertThat(capa.guards()).singleElement().satisfies(g -> {
            assertThat(g.foreignKey()).isEqualTo("fk_evidence_capa_id");
            assertThat(g.child()).isEqualTo("evidence");
            assertThat(g.parameterCount()).isEqualTo(1);
            assertThat(g.sql()).isEqualTo("SELECT count(*) FROM \"evidence\" g WHERE g.\"capa_id\" IN "
                    + "(SELECT f0.\"id\" FROM \"capa\" f0 WHERE f0.\"tenant_id\" = CAST(? AS uuid))");
        });
    }

    @Test
    void a_cascade_self_reference_is_guarded_against_rows_of_other_tenants() {
        Catalog catalog = new Catalog(List.of(tenant("graph")),
                List.of(fk("graph", "parent_id", "graph", Catalog.OnDelete.SET_NULL, true)));

        TableScope graph = FootprintPlanner.plan(catalog, FootprintRules.none()).table("graph").orElseThrow();

        assertThat(graph.guards()).singleElement().satisfies(g -> {
            assertThat(g.parameterCount()).isEqualTo(2);
            assertThat(g.sql()).endsWith(" AND NOT COALESCE((g.\"tenant_id\" = CAST(? AS uuid)), false)");
        });
    }

    @Test
    void erasure_order_is_children_first_then_alphabetical_and_stable() {
        Catalog catalog = new Catalog(List.of(tenant("zeta"), tenant("alpha"), tenant("mid")),
                List.of(fk("alpha", "zeta_id", "zeta", Catalog.OnDelete.NO_ACTION, true),
                        fk("mid", "alpha_id", "alpha", Catalog.OnDelete.RESTRICT, false)));

        Footprint first = FootprintPlanner.plan(catalog, FootprintRules.none());
        Footprint second = FootprintPlanner.plan(catalog, FootprintRules.none());

        assertThat(names(first.erasureOrder())).containsExactly("mid", "alpha", "zeta");
        assertThat(first).isEqualTo(second);
    }

    @Test
    void a_restrict_self_reference_is_set_to_null_first_and_other_self_references_are_left_alone() {
        Catalog catalog = new Catalog(List.of(tenant("tree"), tenant("graph")),
                List.of(fk("tree", "parent_id", "tree", Catalog.OnDelete.RESTRICT, true),
                        fk("graph", "parent_id", "graph", Catalog.OnDelete.CASCADE, false)));

        Footprint footprint = FootprintPlanner.plan(catalog, FootprintRules.none());

        assertThat(footprint.table("tree").orElseThrow().preNulls()).hasSize(1);
        assertThat(footprint.table("graph").orElseThrow().preNulls()).isEmpty();
        assertThat(footprint.table("tree").orElseThrow().preNullSql(footprint.table("tree").orElseThrow().preNulls().get(0)))
                .isEqualTo("UPDATE \"tree\" f0 SET \"parent_id\" = NULL WHERE f0.\"tenant_id\" = CAST(? AS uuid)");
    }

    @Test
    void a_restrict_self_reference_that_refuses_null_cannot_be_erased() {
        Catalog catalog = new Catalog(List.of(tenant("tree")),
                List.of(fk("tree", "parent_id", "tree", Catalog.OnDelete.RESTRICT, false)));

        assertThatThrownBy(() -> FootprintPlanner.plan(catalog, FootprintRules.none()))
                .isInstanceOf(FootprintException.class).hasMessageContaining("fk_tree_parent_id");
    }

    @Test
    void a_cycle_is_broken_on_a_nullable_key_of_a_table_that_owns_its_rows() {
        Catalog catalog = new Catalog(List.of(tenant("a"), tenant("b")),
                List.of(fk("a", "b_id", "b", Catalog.OnDelete.NO_ACTION, true),
                        fk("b", "a_id", "a", Catalog.OnDelete.NO_ACTION, false)));

        Footprint footprint = FootprintPlanner.plan(catalog, FootprintRules.none());

        assertThat(footprint.table("a").orElseThrow().preNulls()).extracting(Catalog.ForeignKey::name)
                .containsExactly("fk_a_b_id");
        assertThat(names(footprint.erasureOrder())).containsExactly("b", "a");
    }

    @Test
    void a_cycle_without_a_nullable_key_is_refused() {
        Catalog catalog = new Catalog(List.of(tenant("a"), tenant("b")),
                List.of(fk("a", "b_id", "b", Catalog.OnDelete.NO_ACTION, false),
                        fk("b", "a_id", "a", Catalog.OnDelete.NO_ACTION, false)));

        assertThatThrownBy(() -> FootprintPlanner.plan(catalog, FootprintRules.none()))
                .isInstanceOf(FootprintException.class).hasMessageContaining("cycle");
    }

    @Test
    void statements_are_built_on_the_predicate() {
        TableScope scope = FootprintPlanner.plan(new Catalog(List.of(tenant("capa")), List.of()),
                FootprintRules.none()).table("capa").orElseThrow();

        assertThat(scope.selectJsonSql()).isEqualTo(
                "SELECT row_to_json(f0)::text FROM \"capa\" f0 WHERE f0.\"tenant_id\" = CAST(? AS uuid) ORDER BY 1");
        assertThat(scope.countSql()).isEqualTo(
                "SELECT count(*) FROM \"capa\" f0 WHERE f0.\"tenant_id\" = CAST(? AS uuid)");
        assertThat(scope.deleteSql()).isEqualTo(
                "DELETE FROM \"capa\" f0 WHERE f0.\"tenant_id\" = CAST(? AS uuid)");
    }

    @Test
    void identifiers_that_could_escape_quoting_are_refused() {
        assertThatThrownBy(() -> new Catalog.Table("capa\"; drop table x; --", "uuid"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FootprintRules(Map.of("standards", "Owner"), Set.of(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Catalog.ForeignKey("k", "a", List.of("x"), "b", List.of(),
                Catalog.OnDelete.CASCADE, false)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void foreign_key_actions_are_read_from_postgres_codes() {
        assertThat(Catalog.OnDelete.fromPostgresCode("a")).isEqualTo(Catalog.OnDelete.NO_ACTION);
        assertThat(Catalog.OnDelete.fromPostgresCode("r")).isEqualTo(Catalog.OnDelete.RESTRICT);
        assertThat(Catalog.OnDelete.fromPostgresCode("c")).isEqualTo(Catalog.OnDelete.CASCADE);
        assertThat(Catalog.OnDelete.fromPostgresCode("n")).isEqualTo(Catalog.OnDelete.SET_NULL);
        assertThat(Catalog.OnDelete.fromPostgresCode("d")).isEqualTo(Catalog.OnDelete.SET_DEFAULT);
        assertThatThrownBy(() -> Catalog.OnDelete.fromPostgresCode("z")).isInstanceOf(IllegalArgumentException.class);
    }
}
