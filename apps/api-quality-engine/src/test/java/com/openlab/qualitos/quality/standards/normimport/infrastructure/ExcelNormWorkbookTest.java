package com.openlab.qualitos.quality.standards.normimport.infrastructure;

import com.openlab.qualitos.quality.standards.normimport.application.UnreadableWorkbookException;
import com.openlab.qualitos.quality.standards.normimport.domain.NormWorkbookParser;
import com.openlab.qualitos.quality.standards.normimport.domain.ParsedNorm;
import com.openlab.qualitos.quality.standards.normimport.domain.RawCell;
import com.openlab.qualitos.quality.standards.normimport.domain.RawRow;
import com.openlab.qualitos.quality.standards.normimport.domain.RawWorkbook;
import com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout;
import com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout.Column;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExcelNormWorkbookTest {

    final ExcelNormWorkbook workbook = new ExcelNormWorkbook();

    byte[] filled(Consumer<XSSFWorkbook> fill) throws Exception {
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(workbook.template()));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            fill.accept(book);
            book.write(out);
            return out.toByteArray();
        }
    }

    static void identity(XSSFWorkbook book) {
        Sheet sheet = book.getSheet(WorkbookLayout.IDENTITY_SHEET);
        String[] values = {"ATELIER-1", "Règles d'atelier", "2026", "Maison"};
        for (int i = 0; i < values.length; i++) {
            sheet.getRow(i).getCell(1).setCellValue(values[i]);
        }
    }

    static Row requirement(XSSFWorkbook book, int index, String... values) {
        Row row = book.getSheet(WorkbookLayout.REQUIREMENTS_SHEET).createRow(index);
        for (int i = 0; i < values.length; i++) {
            row.createCell(i).setCellValue(values[i]);
        }
        return row;
    }

    @Test
    void le_modele_rempli_se_relit_sans_defaut() throws Exception {
        byte[] file = filled(book -> {
            identity(book);
            requirement(book, 1, "8", "Atelier", "8.10", "Accueil", "8.10.1", "Présenter", "Obligatoire", "Fiche", "Élevé");
            requirement(book, 3, "8", "", "8.1", "Rangement", "8.1.1", "Ranger", "Facultatif", "", "");
        });

        ParsedNorm parsed = NormWorkbookParser.parse(workbook.read(file));

        assertThat(parsed.issues()).isEmpty();
        assertThat(parsed.norm().code()).isEqualTo("ATELIER-1");
        assertThat(parsed.norm().publisher()).isEqualTo("Maison");
        assertThat(parsed.norm().clauses()).extracting(c -> c.code()).containsExactly("8.10", "8.1");
    }

    @Test
    void le_modele_vide_se_lit_et_reclame_ses_champs() {
        ParsedNorm parsed = NormWorkbookParser.parse(workbook.read(workbook.template()));
        assertThat(parsed.importable()).isFalse();
        assertThat(parsed.norm().requirements()).isEmpty();
    }

    @Test
    void les_codes_du_modele_sont_au_format_texte() throws Exception {
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(workbook.template()))) {
            Sheet sheet = book.getSheet(WorkbookLayout.REQUIREMENTS_SHEET);
            assertThat(sheet.getColumnStyle(Column.CLAUSE_CODE.ordinal()).getDataFormatString()).isEqualTo("@");
            assertThat(sheet.getDataValidations()).hasSize(2);
            assertThat(book.getSheet(ExcelNormWorkbook.HOWTO_SHEET)).isNotNull();
        }
    }

    @Test
    void nombres_formules_booleens_et_erreurs_gardent_leur_nature() throws Exception {
        RawWorkbook raw = workbook.read(filled(book -> {
            Row row = book.getSheet(WorkbookLayout.REQUIREMENTS_SHEET).createRow(1);
            row.createCell(0).setCellValue(4);
            row.createCell(1).setCellValue(4.1);
            row.createCell(2).setCellValue(0.1 + 4.0);
            row.createCell(3).setCellFormula("\"a\"&\"b\"");
            row.createCell(4).setCellFormula("1/0");
            row.createCell(5).setCellValue(true);
            row.createCell(6).setCellValue(1e300);
            row.createCell(SheetRowsHandler.MAX_COLUMNS).setCellValue("hors champ");
            book.getCreationHelper().createFormulaEvaluator().evaluateAll();
        }));

        RawRow row = raw.requirements().get(1);
        assertThat(row.line()).isEqualTo(2);
        assertThat(row.at(0)).isEqualTo(new RawCell("4", RawCell.Kind.NUMBER));
        assertThat(row.at(1)).isEqualTo(new RawCell("4.1", RawCell.Kind.NUMBER));
        assertThat(row.at(2).text()).isEqualTo("4.1");
        assertThat(row.at(3)).isEqualTo(new RawCell("ab", RawCell.Kind.TEXT));
        assertThat(row.at(4)).isEqualTo(new RawCell("#DIV/0!", RawCell.Kind.ERROR));
        assertThat(row.at(5).text()).isEqualTo("1");
        assertThat(row.at(6).kind()).isEqualTo(RawCell.Kind.NUMBER);
        assertThat(row.cells()).hasSize(7);
        assertThat(row.at(-1)).isEqualTo(RawCell.EMPTY);
    }

    @Test
    void la_lecture_s_arrete_une_ligne_apres_la_limite() throws Exception {
        RawWorkbook raw = workbook.read(filled(book -> {
            for (int i = 1; i <= WorkbookLayout.MAX_REQUIREMENTS + 50; i++) {
                requirement(book, i, "4");
            }
        }));
        assertThat(raw.requirements()).hasSize(WorkbookLayout.MAX_REQUIREMENTS + 2);
    }

    @Test
    void un_texte_partage_repete_dans_des_milliers_de_cellules_est_refuse() throws Exception {
        byte[] file = filled(book -> {
            String text = "x".repeat(30_000);
            for (int i = 1; i <= 300; i++) {
                requirement(book, i, text, text);
            }
        });
        assertThat(file.length).isLessThan(100_000);
        assertThatThrownBy(() -> workbook.read(file))
                .isInstanceOf(UnreadableWorkbookException.class).hasMessageContaining("volumineux");
    }

    @Test
    void ce_qui_n_est_pas_un_classeur_lisible_est_refuse() throws Exception {
        assertThatThrownBy(() -> workbook.read(new byte[]{1, 2, 3, 4})).isInstanceOf(UnreadableWorkbookException.class);
        assertThatThrownBy(() -> workbook.read(new byte[ExcelNormWorkbook.MAX_BYTES + 1]))
                .isInstanceOf(UnreadableWorkbookException.class).hasMessageContaining("5 Mo");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("a.txt"));
            zip.write('a');
        }
        assertThatThrownBy(() -> workbook.read(out.toByteArray())).isInstanceOf(UnreadableWorkbookException.class);
    }
}
