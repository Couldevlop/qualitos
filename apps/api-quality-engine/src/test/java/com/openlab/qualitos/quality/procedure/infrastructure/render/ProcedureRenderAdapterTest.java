package com.openlab.qualitos.quality.procedure.infrastructure.render;

import com.openlab.qualitos.quality.procedure.application.RenderableProcedure;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;

import static com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureFixtures.HASH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProcedureRenderAdapterTest {

    private final ProcedureRenderAdapter adapter = new ProcedureRenderAdapter();

    @Test
    void the_draft_pdf_carries_header_footer_sections_diagrams_and_hash() throws Exception {
        byte[] pdf = adapter.renderPdf(ProcedureFixtures.sample(false));

        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            int n = doc.getNumberOfPages();
            assertThat(n).isGreaterThan(1);
            String text = new PDFTextStripper().getText(doc);
            assertThat(text).contains("Proc\u00e9dure : Ma\u00eetrise des non-conformit\u00e9s",
                    "BROUILLON NON APPROUV\u00c9", "Page 1 / " + n, "Page " + n + " / " + n,
                    "Empreinte SHA-256 du contenu : " + HASH, "Criticit\u00e9", "15",
                    "D\u00e9clencheur : R\u00e9ception d\u2019une demande", "\u00ab la ma\u00eetrise \u00bb",
                    "Pilote du processus", "PROCESSUS",
                    "7.4 Le r\u00e9sultat est-il conforme ? \u2014 Contr\u00f4leur");
            assertThat(doc.getDocumentInformation().getTitle()).isEqualTo("Proc\u00e9dure : Ma\u00eetrise des non-conformit\u00e9s");
        }
    }

    @Test
    void the_approved_pdf_no_longer_says_draft() throws Exception {
        try (PDDocument doc = Loader.loadPDF(adapter.renderPdf(ProcedureFixtures.sample(true)))) {
            String text = new PDFTextStripper().getText(doc);
            assertThat(text).doesNotContain("BROUILLON NON APPROUV").contains("Version 1.0");
        }
    }

    @Test
    void a_very_long_title_is_shortened_in_the_page_header() throws Exception {
        RenderableProcedure p = new RenderableProcedure("Org", "T".repeat(400), "PR-X-001", "0.1", "Brouillon",
                false, "", "", "", "", List.of(), HASH, null);
        try (PDDocument doc = Loader.loadPDF(adapter.renderPdf(p))) {
            assertThat(new PDFTextStripper().getText(doc)).contains("...");
        }
    }

    @Test
    void the_word_document_has_header_page_fields_tables_and_pictures() throws Exception {
        byte[] docx = adapter.renderDocx(ProcedureFixtures.sample(false));

        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(docx))) {
            assertThat(doc.getHeaderList()).hasSize(1);
            assertThat(doc.getHeaderList().get(0).getText()).contains("PR-QUA-001", "Version 0.1",
                    "BROUILLON NON APPROUV\u00c9");
            assertThat(doc.getHeaderList().get(0).getParagraphs().get(0).getCTP().getPPr().getPBdr().getBottom()
                    .xgetColor().getStringValue()).isEqualToIgnoringCase("1B5FB8");
            String footer = doc.getFooterList().get(0)._getHdrFtr().xmlText();
            assertThat(footer).contains("PAGE", "NUMPAGES", "fldChar");
            assertThat(doc.getAllPictures()).hasSize(3);
            assertThat(doc.getTables()).hasSizeGreaterThanOrEqualTo(6);
            XWPFTable risks = doc.getTables().stream()
                    .filter(t -> t.getRow(0).getCell(0).getText().equals("Risque")).findFirst().orElseThrow();
            assertThat(risks.getRow(0).getCell(3).getText()).isEqualTo("Criticit\u00e9");
            assertThat(risks.getRow(1).getCell(3).getText()).isEqualTo("15");
            assertThat(risks.getRow(0).getCell(0).getColor()).isEqualTo("E7EEF8");
            assertThat(risks.getCTTbl().getTblPr().getTblLayout().getType().toString()).isEqualTo("fixed");
            assertThat(doc.getDocument().getBody().getSectPr().getPgSz().getW().toString()).isEqualTo("11906");
            try (XWPFWordExtractor x = new XWPFWordExtractor(doc)) {
                assertThat(x.getText()).contains("Proc\u00e9dure : Ma\u00eetrise des non-conformit\u00e9s",
                        "Empreinte SHA-256 du contenu : " + HASH, "\u2022  ISO 9001 : exigences");
            }
        }
    }

    @Test
    void the_approved_word_document_no_longer_says_draft() throws Exception {
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(
                adapter.renderDocx(ProcedureFixtures.sample(true))))) {
            assertThat(doc.getHeaderList().get(0).getText()).doesNotContain("BROUILLON");
        }
    }

    @Test
    void an_empty_procedure_still_renders_in_both_formats() throws Exception {
        RenderableProcedure empty = new RenderableProcedure(null, null, null, null, null, false, null, null, null,
                null, null, null, null);
        try (PDDocument doc = Loader.loadPDF(adapter.renderPdf(empty))) {
            assertThat(doc.getNumberOfPages()).isEqualTo(1);
        }
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(adapter.renderDocx(empty)))) {
            assertThat(doc.getTables()).hasSize(1);
        }
    }

    @Test
    void a_null_procedure_is_refused() {
        assertThatThrownBy(() -> adapter.renderPdf(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> adapter.renderDocx(null)).isInstanceOf(NullPointerException.class);
    }
}
