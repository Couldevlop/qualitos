package com.openlab.qualitos.quality.procedure.infrastructure.render;

import com.openlab.qualitos.quality.procedure.application.RenderableProcedure.Section;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLabel;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLanguage;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Block;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProcedureBlocksTest {

    @Test
    void a_risk_table_gains_a_criticality_column() {
        ProcedureBlocks.Table t = ProcedureBlocks.view(
                List.of("Risque", "Gravit\u00e9 (1-5)", "Probabilit\u00e9 (1-5)", "Ma\u00eetrise"),
                List.of(List.of("A", "4", "3", "x"), List.of("B", "abc", "2"), List.of("C", "1.5", "3", "y"),
                        Arrays.asList("D", null, "0", "z")), ProcedureLanguage.FR);

        assertThat(t.cols()).containsExactly("Risque", "Gravit\u00e9 (1-5)", "Probabilit\u00e9 (1-5)", "Criticit\u00e9",
                "Ma\u00eetrise");
        assertThat(t.rows().get(0)).containsExactly("A", "4", "3", "12", "x");
        assertThat(t.rows().get(1)).containsExactly("B", "abc", "2", "2", "");
        assertThat(t.rows().get(2).get(3)).isEqualTo("4.5");
        assertThat(t.rows().get(3).get(3)).isEqualTo("1");
    }

    /** La criticit\u00e9 se calcule aussi sur les en-t\u00eates des autres langues de r\u00e9daction. */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(ProcedureLanguage.class)
    void the_criticality_column_exists_in_every_language(ProcedureLanguage l) {
        ProcedureBlocks.Table t = ProcedureBlocks.view(ProcedureLabel.all(l, ProcedureLabel.RISQUE,
                ProcedureLabel.GRAVITE, ProcedureLabel.PROBABILITE, ProcedureLabel.MAITRISE),
                List.of(List.of("A", "4", "3", "x")), l);
        assertThat(t.cols().get(3)).isEqualTo(ProcedureLabel.CRITICITE.in(l));
        assertThat(t.rows().get(0)).containsExactly("A", "4", "3", "12", "x");
    }

    @Test
    void an_ordinary_table_is_only_padded() {
        ProcedureBlocks.Table t = ProcedureBlocks.view(List.of("Terme", "D\u00e9finition"),
                Arrays.asList(List.of("NC"), null), ProcedureLanguage.FR);
        assertThat(t.cols()).containsExactly("Terme", "D\u00e9finition");
        assertThat(t.rows()).containsExactly(List.of("NC", ""), List.of("", ""));
    }

    @Test
    void blocks_follow_the_mockup_export_order() {
        List<Block> b = ProcedureBlocks.of(ProcedureFixtures.sample(false));

        assertThat(b.get(0)).isEqualTo(new ProcedureBlocks.Title("Proc\u00e9dure : Ma\u00eetrise des non-conformit\u00e9s"));
        assertThat(((ProcedureBlocks.Table) b.get(1)).cols()).containsExactly("Organisation", "Code", "Version", "Statut",
                "Application", "Pilote", "R\u00e9dacteur");
        assertThat(b.get(b.size() - 1)).isEqualTo(
                new ProcedureBlocks.Para("Empreinte SHA-256 du contenu : " + ProcedureFixtures.HASH, true));
        assertThat(b).filteredOn(ProcedureBlocks.Diagram.class::isInstance).hasSize(3);
        assertThat(b).contains(new ProcedureBlocks.Heading("7. Description du processus"),
                new ProcedureBlocks.Para("D\u00e9clencheur : R\u00e9ception d\u2019une demande", false),
                new ProcedureBlocks.SubHeading("7.4 Le r\u00e9sultat est-il conforme ? \u2014 Contr\u00f4leur"),
                new ProcedureBlocks.Bullets(List.of("ISO 9001 : exigences")));
    }

    @Test
    void missing_values_and_unknown_kinds_do_not_break_the_export() {
        List<Block> b = ProcedureBlocks.of(new com.openlab.qualitos.quality.procedure.application.RenderableProcedure(
                null, null, null, null, null, false, null, null, null, null,
                Arrays.asList(null, new Section("1", "Inconnu", "AUTRE", null, null, null, null, null, null, null),
                        ProcedureFixtures.stepsSection("2", null, List.of())),
                null, null));
        assertThat(((ProcedureBlocks.Table) b.get(1)).rows().get(0).get(6)).isEqualTo("\u2014");
        assertThat(b).contains(new ProcedureBlocks.Heading("1. Inconnu"));
        assertThat(b).filteredOn(ProcedureBlocks.Diagram.class::isInstance).isEmpty();
    }
}
