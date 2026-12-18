package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class DocumentTextExtractorTest {

    static byte[] pdf(String... pages) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (String text : pages) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    cs.newLineAtOffset(50, 700);
                    cs.showText(text);
                    cs.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    static byte[] docx(String... paragraphs) throws IOException {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (String p : paragraphs) {
                doc.createParagraph().createRun().setText(p);
            }
            doc.write(out);
            return out.toByteArray();
        }
    }

    @Test
    void un_pdf_se_lit_page_par_page() throws IOException {
        var extracted = DocumentTextExtractor.extract(DocumentTextExtractor.PDF,
                pdf("Engagement d'amelioration continue", "Communication de la politique"), 10_000).orElseThrow();
        assertThat(extracted.paginated()).isTrue();
        assertThat(extracted.pages()).hasSize(2);
        assertThat(extracted.pages().get(0)).contains("Engagement d'amelioration continue");
        assertThat(extracted.pages().get(1)).contains("Communication de la politique");
    }

    @Test
    void la_lecture_d_un_pdf_s_arrete_au_plafond() throws IOException {
        var extracted = DocumentTextExtractor.extract(DocumentTextExtractor.PDF,
                pdf("Premiere page assez longue", "Deuxieme page", "Troisieme page"), 5).orElseThrow();
        assertThat(extracted.pages()).hasSize(1);
    }

    static byte[] blankPdf(int pages) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < pages; i++) {
                doc.addPage(new PDPage());
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void une_page_sans_contenu_garde_sa_place_dans_la_numerotation() throws IOException {
        byte[] bytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("Revue de direction");
                cs.endText();
            }
            doc.save(out);
            bytes = out.toByteArray();
        }
        var extracted = DocumentTextExtractor.extract(DocumentTextExtractor.PDF, bytes, 10_000).orElseThrow();
        assertThat(extracted.pages()).hasSize(2);
        assertThat(extracted.pages().get(0)).isEmpty();
        assertThat(extracted.pages().get(1)).contains("Revue de direction");
    }

    @Test
    void au_dela_du_nombre_maximal_de_pages_rien_n_est_lu() throws IOException {
        String[] pages = new String[DocumentTextExtractor.MAX_PAGES + 10];
        for (int i = 0; i < pages.length; i++) {
            pages[i] = "Page " + (i + 1);
        }
        var extracted = DocumentTextExtractor.extract(DocumentTextExtractor.PDF, pdf(pages), 1_000_000)
                .orElseThrow();
        assertThat(extracted.pages()).hasSize(DocumentTextExtractor.MAX_PAGES);
        assertThat(extracted.pages().get(DocumentTextExtractor.MAX_PAGES - 1))
                .contains("Page " + DocumentTextExtractor.MAX_PAGES);
    }

    @Test
    void un_pdf_de_milliers_de_pages_blanches_se_lit_en_temps_borne() throws IOException {
        // Page par page, l'extraction reparcourait l'arbre à chaque page : 8 000 pages
        // blanches tenaient le moteur 15 s, et le plafond de caractères n'arrêtait rien.
        byte[] bytes = blankPdf(20_000);
        var extracted = assertTimeoutPreemptively(Duration.ofSeconds(10),
                () -> DocumentTextExtractor.extract(DocumentTextExtractor.PDF, bytes, 25_000)).orElseThrow();
        assertThat(extracted.pages()).hasSizeLessThanOrEqualTo(DocumentTextExtractor.MAX_PAGES)
                .allMatch(String::isEmpty);
    }

    @Test
    void un_docx_se_lit_d_un_bloc_sans_page() throws IOException {
        var extracted = DocumentTextExtractor.extract(DocumentTextExtractor.DOCX,
                docx("Politique qualité", "Nous nous engageons à améliorer"), 10_000).orElseThrow();
        assertThat(extracted.paginated()).isFalse();
        assertThat(extracted.pages()).singleElement().asString()
                .contains("Politique qualité").contains("Nous nous engageons à améliorer");
        assertThat(DocumentTextExtractor.extract(DocumentTextExtractor.DOCX, docx("abcdefghij"), 4)
                .orElseThrow().pages().get(0)).isEqualTo("abcd");
    }

    @Test
    void un_texte_brut_se_lit_tel_quel() {
        var extracted = DocumentTextExtractor.extract("text/markdown",
                "# Politique\nNous nous engageons".getBytes(StandardCharsets.UTF_8), 10_000).orElseThrow();
        assertThat(extracted.paginated()).isFalse();
        assertThat(extracted.pages()).containsExactly("# Politique\nNous nous engageons");
    }

    @Test
    void un_format_non_textuel_ou_un_fichier_corrompu_ne_se_lit_pas() {
        assertThat(DocumentTextExtractor.extract("image/png", new byte[]{1, 2, 3}, 100)).isEmpty();
        assertThat(DocumentTextExtractor.extract(DocumentTextExtractor.PDF, new byte[]{1, 2, 3}, 100)).isEmpty();
        assertThat(DocumentTextExtractor.extract(DocumentTextExtractor.DOCX, new byte[]{1, 2, 3}, 100)).isEmpty();
        assertThat(DocumentTextExtractor.extract(null, new byte[]{1}, 100)).isEmpty();
        assertThat(DocumentTextExtractor.extract("text/plain", null, 100)).isEmpty();
        assertThat(DocumentTextExtractor.extract("text/plain", new byte[0], 100)).isEmpty();
    }
}
