package com.openlab.qualitos.quality.procedure.infrastructure.render;

import com.openlab.qualitos.quality.procedure.application.RenderableProcedure;
import com.openlab.qualitos.quality.procedure.application.RenderableProcedure.Step;
import com.openlab.qualitos.quality.procedure.application.RenderableProcedure.Turtle;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureFixtures.step;
import static com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureFixtures.stepsSection;
import static com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureFixtures.with;
import static org.assertj.core.api.Assertions.assertThat;

class ProcedureDiagramsTest {

    private static List<Drawing.Poly> polys(Drawing d) {
        return d.shapes().stream().filter(Drawing.Poly.class::isInstance).map(Drawing.Poly.class::cast).toList();
    }

    private static List<Drawing.Box> boxes(Drawing d) {
        return d.shapes().stream().filter(Drawing.Box.class::isInstance).map(Drawing.Box.class::cast).toList();
    }

    @Test
    void the_flowchart_keeps_seven_lanes_and_routes_the_no_branch_back() {
        Drawing d = ProcedureDiagrams.flow(ProcedureFixtures.sample(false));

        assertThat(d.width()).isEqualTo(7 * 180 + 50);
        assertThat(d.height()).isEqualTo(42 + 11 * 100);
        assertThat(d.texts()).contains("Auditeur interne", "Oui", "Non", "R\u00e9ception d\u2019une", "demande",
                "Produit conforme").doesNotContain("Directeur g\u00e9n\u00e9ral");
        // La décision (étape 4) renvoie à l'étape 3 par le bord droit.
        assertThat(polys(d)).anySatisfy(p -> assertThat(p.points()).anySatisfy(pt -> assertThat(pt[0]).isEqualTo(1296.0)));
        assertThat(polys(d)).anySatisfy(p -> {
            assertThat(p.closed()).isTrue();
            assertThat(p.fill()).isEqualTo(ProcedureDiagrams.OSOFT);
        });
    }

    @Test
    void an_out_of_range_return_step_falls_back_to_the_previous_one_and_defaults_apply() {
        RenderableProcedure p = with(List.of(stepsSection("1", "", List.of(
                step("Faire", "", false, 0), step("Contr\u00f4ler ?", "Contr\u00f4leur", true, 0),
                step("Contr\u00f4ler encore ?", "Contr\u00f4leur", true, 99)))), false);

        Drawing d = ProcedureDiagrams.flow(p);

        assertThat(d.texts()).contains("D\u00e9clencheur", "Fin du processus", "\u2014");
        assertThat(d.texts().stream().filter("Non"::equals).count()).isEqualTo(2);
        // deux boucles, décalées de 8 unités sur la droite
        assertThat(polys(d)).anySatisfy(x -> assertThat(x.points()).anySatisfy(pt -> assertThat(pt[0]).isEqualTo(d.width() - 22)));
    }

    @Test
    void no_steps_means_no_flowchart() {
        assertThat(ProcedureDiagrams.flow(with(List.of(), false))).isNull();
        assertThat(ProcedureDiagrams.flow(with(List.of(stepsSection("1", "x", List.of())), false))).isNull();
        assertThat(ProcedureDiagrams.flow(with(null, false))).isNull();
    }

    @Test
    void the_org_chart_puts_the_pilot_on_top_of_the_other_functions() {
        Drawing d = ProcedureDiagrams.org(ProcedureFixtures.sample(false));

        assertThat(d.width()).isEqualTo(7 * 170 + 20);
        assertThat(d.texts()).contains("Pilote du processus", "Responsable qualit\u00e9", "Directeur g\u00e9n\u00e9ral");
        assertThat(boxes(d).stream().filter(b -> ProcedureDiagrams.SOFT.equals(b.fill())).count()).isEqualTo(7);
    }

    @Test
    void the_org_chart_stops_at_eight_children_and_survives_without_steps() {
        List<Step> many = new ArrayList<>();
        IntStream.range(0, 10).forEach(i -> many.add(step("A" + i, "Fonction " + i, false, 0)));
        Drawing d = ProcedureDiagrams.org(with(List.of(stepsSection("1", "x", many)), false));
        assertThat(boxes(d).stream().filter(b -> ProcedureDiagrams.SOFT.equals(b.fill())).count()).isEqualTo(8);

        Drawing alone = ProcedureDiagrams.org(with(List.of(), false));
        assertThat(alone.width()).isEqualTo(2 * 170 + 20);
        assertThat(polys(alone)).isEmpty();
    }

    @Test
    void the_turtle_lists_items_with_bullets_and_truncates_a_full_box() {
        Drawing d = ProcedureDiagrams.turtle(ProcedureFixtures.sample(false));
        assertThat(d.width()).isEqualTo(760);
        assertThat(d.texts()).contains("PROCESSUS", "Ressources (avec quoi ?)", "\u2022 \u00c9quipe form\u00e9e",
                "\u2022 Taux de conformit\u00e9", "Indicateurs de pilotage (quoi mesurer ?)");

        List<String> ten = IntStream.range(0, 10).mapToObj(i -> "R" + i).toList();
        Drawing full = ProcedureDiagrams.turtle(with(List.of(ProcedureFixtures.turtle("1",
                new Turtle(null, null, ten, null, null, null))), false));
        assertThat(full.texts()).contains("\u2022 R0", "\u2022 R4", "\u2022 \u2026").doesNotContain("\u2022 R6");
        assertThat(boxes(full)).anySatisfy(b -> assertThat(b.topOnly()).isTrue());
    }

    @Test
    void no_turtle_section_means_no_turtle_and_an_empty_one_still_draws() {
        assertThat(ProcedureDiagrams.turtle(with(List.of(), false))).isNull();
        assertThat(ProcedureDiagrams.turtle(with(List.of(ProcedureFixtures.turtle("1", null)), false)).texts())
                .contains("PROCESSUS");
    }
}
