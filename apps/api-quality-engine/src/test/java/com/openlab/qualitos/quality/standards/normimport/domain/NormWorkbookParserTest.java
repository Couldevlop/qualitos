package com.openlab.qualitos.quality.standards.normimport.domain;

import com.openlab.qualitos.quality.standards.normimport.domain.ImportIssue.Code;
import com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout.Column;
import com.openlab.qualitos.quality.standards.ObligationLevel;
import com.openlab.qualitos.quality.standards.RiskLevel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class NormWorkbookParserTest {

    static RawRow row(int line, String... values) {
        return new RawRow(line, Arrays.stream(values).map(v -> new RawCell(v, RawCell.Kind.TEXT)).toList());
    }

    static final List<RawRow> IDENTITY = List.of(row(1, "Code *", "ATELIER-1"), row(2, "Nom *", "Règles d'atelier"),
            row(3, "Version *", "2026"), row(4, "Éditeur", "Maison"));
    static final RawRow HEADER = row(1, Arrays.stream(Column.values()).map(Column::label).toArray(String[]::new));

    static ParsedNorm parse(RawRow... rows) {
        return NormWorkbookParser.parse(new RawWorkbook(IDENTITY,
                Stream.concat(Stream.of(HEADER), Arrays.stream(rows)).toList()));
    }

    static List<Code> codes(ParsedNorm parsed) {
        return parsed.issues().stream().map(ImportIssue::code).toList();
    }

    @Test
    void une_norme_complete_se_lit_en_sections_clauses_et_exigences() {
        ParsedNorm parsed = parse(
                row(2, "4", "Atelier", "4.1", "Accueil", "4.1.1", "Présenter les consignes", "Obligatoire", "Fiche", "Élevé"),
                row(3, "4", "", "4.1", "", "4.1.2", "Rappeler les consignes", "recommande", "", ""),
                row(4, "4", "Atelier", "4.2", "Rangement", "4.2.1", "Ranger", "MAY", "", "LOW"),
                row(6, "5", "Contrôle", "4.1", "Accueil", "4.1.1", "Contrôler", " facultatif ", "", "critique"));

        assertThat(parsed.issues()).isEmpty();
        assertThat(parsed.importable()).isTrue();
        ImportedNorm norm = parsed.norm();
        assertThat(norm.code()).isEqualTo("ATELIER-1");
        assertThat(norm.name()).isEqualTo("Règles d'atelier");
        assertThat(norm.version()).isEqualTo("2026");
        assertThat(norm.publisher()).isEqualTo("Maison");
        assertThat(norm.sections()).extracting(ImportedNorm.Section::code, ImportedNorm.Section::title)
                .containsExactly(tuple("4", "Atelier"), tuple("5", "Contrôle"));
        assertThat(norm.clauses()).extracting(ImportedNorm.Clause::code, ImportedNorm.Clause::title)
                .containsExactly(tuple("4.1", "Accueil"), tuple("4.2", "Rangement"), tuple("4.1", "Accueil"));
        assertThat(norm.requirements()).containsExactly(
                new ImportedNorm.Requirement("4.1.1", "Présenter les consignes", ObligationLevel.MUST, "Fiche", RiskLevel.HIGH),
                new ImportedNorm.Requirement("4.1.2", "Rappeler les consignes", ObligationLevel.SHOULD, "", null),
                new ImportedNorm.Requirement("4.2.1", "Ranger", ObligationLevel.MAY, "", RiskLevel.LOW),
                new ImportedNorm.Requirement("4.1.1", "Contrôler", ObligationLevel.MAY, "", RiskLevel.CRITICAL));
    }

    @Test
    void les_colonnes_se_retrouvent_par_leur_titre_quel_que_soit_leur_ordre() {
        List<String> labels = new ArrayList<>(Arrays.stream(Column.values()).map(c -> c.label().toUpperCase()).toList());
        java.util.Collections.reverse(labels);
        labels.add("Remarque");
        ParsedNorm parsed = NormWorkbookParser.parse(new RawWorkbook(IDENTITY, List.of(
                row(1, labels.toArray(String[]::new)),
                row(2, "Moyen", "Fiche", "Obligatoire", "Texte", "4.1.1", "Accueil", "4.1", "Atelier", "4", "libre"))));

        assertThat(parsed.issues()).isEmpty();
        assertThat(parsed.norm().requirements()).singleElement()
                .extracting(ImportedNorm.Requirement::text).isEqualTo("Texte");
    }

    @Test
    void chaque_defaut_est_releve_a_sa_ligne() {
        ParsedNorm parsed = parse(
                row(2, "4", "Atelier", "4.1", "Accueil", "4.1.1", "Texte", "Obligatoire", "", ""),
                row(3, "4", "Autre titre", "4.1", "", "4.1.1", "Texte", "Peut-être", "", "Énorme"),
                row(4, "4", "", "4.2", "", "", "", "", "", ""),
                row(5, "4", "", "4.1", "", "x".repeat(31), "Texte", "Obligatoire", "", ""));

        assertThat(parsed.importable()).isFalse();
        assertThat(parsed.issues()).extracting(ImportIssue::line, ImportIssue::code, ImportIssue::column)
                .containsExactlyInAnyOrder(
                        tuple(3, Code.VALUE_UNKNOWN, "Obligation"),
                        tuple(3, Code.VALUE_UNKNOWN, "Risque si absente"),
                        tuple(3, Code.TITLE_MISMATCH, "Titre de la section"),
                        tuple(3, Code.DUPLICATE_REQUIREMENT, "Exigence"),
                        tuple(4, Code.VALUE_REQUIRED, "Exigence"),
                        tuple(4, Code.VALUE_REQUIRED, "Texte de l'exigence"),
                        tuple(4, Code.VALUE_REQUIRED, "Obligation"),
                        tuple(5, Code.VALUE_TOO_LONG, "Exigence"));
        assertThat(parsed.issues()).allMatch(i -> i.sheet().equals("Exigences"));
    }

    @Test
    void un_titre_absent_a_la_premiere_ligne_se_reclame() {
        assertThat(parse(row(2, "4", "", "4.1", "", "4.1.1", "Texte", "Obligatoire", "", "")).issues())
                .extracting(ImportIssue::code, ImportIssue::column)
                .containsExactly(tuple(Code.VALUE_REQUIRED, "Titre de la section"),
                        tuple(Code.VALUE_REQUIRED, "Titre de la clause"));
    }

    @Test
    void un_code_saisi_en_nombre_previent_sans_bloquer() {
        RawCell text = new RawCell("Texte", RawCell.Kind.TEXT);
        RawCell must = new RawCell("Obligatoire", RawCell.Kind.TEXT);
        ParsedNorm parsed = parse(new RawRow(2, List.of(new RawCell("8", RawCell.Kind.NUMBER), text,
                new RawCell("8.1", RawCell.Kind.NUMBER), text, new RawCell("46026", RawCell.Kind.NUMBER), text, must)));

        assertThat(parsed.importable()).isTrue();
        assertThat(parsed.issues()).extracting(ImportIssue::code, ImportIssue::value)
                .containsExactly(tuple(Code.NUMERIC_CODE, "8.1"), tuple(Code.NUMERIC_CODE, "46026"));
        assertThat(parsed.issues()).noneMatch(ImportIssue::blocking);
    }

    @Test
    void une_cellule_en_erreur_ne_devient_pas_un_texte() {
        ParsedNorm parsed = parse(new RawRow(2, List.of(new RawCell("4", RawCell.Kind.TEXT),
                new RawCell("#REF!", RawCell.Kind.ERROR))));
        assertThat(codes(parsed)).contains(Code.CELL_IN_ERROR);
        assertThat(parsed.importable()).isFalse();
    }

    @Test
    void une_feuille_absente_une_colonne_absente_ou_aucune_exigence_se_disent() {
        ParsedNorm empty = NormWorkbookParser.parse(new RawWorkbook(List.of(), List.of()));
        assertThat(empty.issues()).extracting(ImportIssue::code, ImportIssue::sheet)
                .containsExactly(tuple(Code.SHEET_MISSING, "Norme"), tuple(Code.SHEET_MISSING, "Exigences"));
        assertThat(empty.norm().code()).isEmpty();

        assertThat(codes(parse())).containsExactly(Code.NO_REQUIREMENT);

        ParsedNorm noRisk = NormWorkbookParser.parse(new RawWorkbook(IDENTITY, List.of(
                row(1, Arrays.stream(Column.values()).limit(8).map(Column::label).toArray(String[]::new)),
                row(2, "4"))));
        assertThat(noRisk.issues()).singleElement().satisfies(i -> {
            assertThat(i.code()).isEqualTo(Code.COLUMN_MISSING);
            assertThat(i.column()).isEqualTo("Risque si absente");
        });
    }

    @Test
    void l_identite_de_la_norme_est_obligatoire_sauf_l_editeur() {
        ParsedNorm parsed = NormWorkbookParser.parse(new RawWorkbook(
                List.of(row(1, "CODE :", ""), row(2, "Nom", "n".repeat(501)), row(3, "Nom", "second"), row(4, "Note", "x")),
                List.of(HEADER, row(2, "4", "A", "4.1", "B", "4.1.1", "Texte", "Obligatoire"))));

        assertThat(parsed.issues()).extracting(ImportIssue::code, ImportIssue::line, ImportIssue::column)
                .containsExactly(tuple(Code.VALUE_REQUIRED, 1, "Code"), tuple(Code.VALUE_TOO_LONG, 2, "Nom"),
                        tuple(Code.VALUE_REQUIRED, 0, "Version"));
        assertThat(parsed.norm().publisher()).isEmpty();
    }

    @Test
    void trop_d_exigences_ou_trop_de_texte_ne_s_importe_pas() {
        RawRow[] many = new RawRow[WorkbookLayout.MAX_REQUIREMENTS + 1];
        for (int i = 0; i < many.length; i++) {
            many[i] = row(i + 2, "4", "A", "4.1", "B", "E" + i, "Texte", "Obligatoire");
        }
        ParsedNorm crowded = parse(many);
        assertThat(codes(crowded)).containsExactly(Code.TOO_MANY_REQUIREMENTS);
        assertThat(crowded.norm().requirements()).hasSize(WorkbookLayout.MAX_REQUIREMENTS);

        RawRow[] heavy = new RawRow[201];
        for (int i = 0; i < heavy.length; i++) {
            heavy[i] = row(i + 2, "4", "A", "4.1", "B", "E" + i, "x".repeat(5_000), "Obligatoire");
        }
        assertThat(codes(parse(heavy))).containsExactly(Code.TEXT_TOO_LARGE);
    }

    @Test
    void un_libelle_demesure_n_en_est_pas_un() {
        assertThat(WorkbookLayout.normalize("  Éditeur : * ")).isEqualTo("editeur");
        assertThat(WorkbookLayout.normalize(" :*")).isEmpty();
        assertThat(WorkbookLayout.normalize("Code" + " :".repeat(5_000) + "x")).isEmpty();
    }

    @Test
    void la_valeur_rappelee_est_abregee_et_le_code_deja_pris_passe_en_tete() {
        assertThat(ImportIssue.codeAlreadyUsed("c".repeat(100)).value()).hasSize(ImportIssue.MAX_VALUE + 1).endsWith("…");
        ParsedNorm parsed = parse().with(ImportIssue.codeAlreadyUsed("ATELIER-1"));
        assertThat(codes(parsed)).containsExactly(Code.CODE_ALREADY_USED, Code.NO_REQUIREMENT);
    }
}
