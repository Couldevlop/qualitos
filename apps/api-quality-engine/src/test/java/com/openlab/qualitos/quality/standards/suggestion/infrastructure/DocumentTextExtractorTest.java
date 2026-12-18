package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.zip.DeflaterOutputStream;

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

    /** Un flux compressé qui se décompresse en {@code megabytes} Mo d'espaces. */
    static COSStream inflating(PDDocument doc, int megabytes) throws IOException {
        COSStream stream = doc.getDocument().createCOSStream();
        stream.setItem(COSName.FILTER, COSName.FLATE_DECODE);
        try (OutputStream out = new DeflaterOutputStream(stream.createRawOutputStream())) {
            byte[] chunk = new byte[1024 * 1024];
            Arrays.fill(chunk, (byte) ' ');
            for (int i = 0; i < megabytes; i++) {
                out.write(chunk);
            }
        }
        return stream;
    }

    static int overBudgetMegabytes() {
        return (int) (DocumentTextExtractor.MAX_DECODED_CONTENT_BYTES / (1024 * 1024)) + 16;
    }

    @Test
    void un_flux_de_contenu_qui_se_decompresse_au_dela_du_plafond_rend_le_fichier_illisible() throws IOException {
        byte[] bytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            page.setContents(new PDStream(inflating(doc, overBudgetMegabytes())));
            doc.save(out);
            bytes = out.toByteArray();
        }
        assertThat(bytes.length).as("quelques centaines de Ko sur disque").isLessThan(1024 * 1024);

        assertThat(assertTimeoutPreemptively(Duration.ofSeconds(10),
                () -> DocumentTextExtractor.extract(DocumentTextExtractor.PDF, bytes, 25_000))).isEmpty();
    }

    @Test
    void un_formulaire_appele_par_la_page_compte_dans_le_plafond() throws IOException {
        byte[] bytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            COSStream form = inflating(doc, overBudgetMegabytes());
            form.setItem(COSName.SUBTYPE, COSName.FORM);
            COSStream image = doc.getDocument().createCOSStream();
            image.setItem(COSName.SUBTYPE, COSName.IMAGE);
            PDResources resources = new PDResources();
            resources.getCOSObject().setItem(COSName.XOBJECT, new COSDictionary());
            resources.getCOSObject().getCOSDictionary(COSName.XOBJECT).setItem(COSName.getPDFName("Im1"), image);
            resources.getCOSObject().getCOSDictionary(COSName.XOBJECT).setItem(COSName.getPDFName("Fm1"), form);
            page.setResources(resources);
            doc.save(out);
            bytes = out.toByteArray();
        }
        assertThat(DocumentTextExtractor.extract(DocumentTextExtractor.PDF, bytes, 25_000)).isEmpty();
    }

    @Test
    void un_contenu_sous_le_plafond_se_lit() throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            page.setContents(new PDStream(inflating(doc, 1)));
            doc.save(out);
            try (PDDocument read = Loader.loadPDF(out.toByteArray())) {
                assertThat(DocumentTextExtractor.decodedContentExceeds(read, 2L * 1024 * 1024)).isFalse();
                assertThat(DocumentTextExtractor.decodedContentExceeds(read, 1024)).isTrue();
            }
        }
    }

    static COSStream raw(PDDocument doc, byte[] encoded, COSBase filter) throws IOException {
        COSStream stream = doc.getDocument().createCOSStream();
        if (filter != null) {
            stream.setItem(COSName.FILTER, filter);
        }
        try (OutputStream out = stream.createRawOutputStream()) {
            out.write(encoded);
        }
        return stream;
    }

    static boolean exceeds(COSStream content, long budget) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            page.setContents(new PDStream(content));
            doc.save(out);
            try (PDDocument read = Loader.loadPDF(out.toByteArray())) {
                return DocumentTextExtractor.decodedContentExceeds(read, budget);
            }
        }
    }

    @Test
    void un_flux_non_compresse_ou_d_un_autre_filtre_compte_aussi() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            byte[] text = "BT ET ".repeat(100).getBytes(StandardCharsets.US_ASCII);
            assertThat(exceeds(raw(doc, text, null), 10_000)).isFalse();
            assertThat(exceeds(raw(doc, text, null), 100)).isTrue();

            byte[] hex = "4254204554>".getBytes(StandardCharsets.US_ASCII);
            assertThat(exceeds(raw(doc, hex, COSName.ASCII_HEX_DECODE), 1_000_000)).isFalse();
            // Un autre filtre n'est décodé que si son pire cas tient dans le budget.
            assertThat(exceeds(raw(doc, hex, COSName.ASCII_HEX_DECODE), 1_000)).isTrue();
            COSArray chain = new COSArray();
            chain.add(COSName.ASCII_HEX_DECODE);
            chain.add(COSName.FLATE_DECODE);
            assertThat(exceeds(raw(doc, hex, chain), 1_000)).isTrue();
        }
    }

    @Test
    void les_formulaires_imbriques_se_comptent_une_fois_et_a_profondeur_bornee() throws IOException {
        byte[] bytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            PDStream shared = new PDStream(raw(doc, "BT ET".getBytes(StandardCharsets.US_ASCII), null));
            page.setContents(List.of(shared, shared));
            // Une chaîne de formulaires plus profonde que la borne, dont le premier s'appelle lui-même.
            COSStream top = null;
            COSStream previous = null;
            for (int i = 0; i < 15; i++) {
                COSStream form = raw(doc, "q Q".getBytes(StandardCharsets.US_ASCII), null);
                form.setItem(COSName.SUBTYPE, COSName.FORM);
                if (previous != null) {
                    previous.setItem(COSName.RESOURCES, xobjects("Fm", form));
                } else {
                    top = form;
                }
                previous = form;
            }
            COSDictionary pageXObjects = new COSDictionary();
            pageXObjects.setItem(COSName.getPDFName("Fm0"), top);
            pageXObjects.setItem(COSName.getPDFName("Fm0bis"), top);
            pageXObjects.setItem(COSName.getPDFName("Nom"), COSName.FORM);
            COSDictionary resources = new COSDictionary();
            resources.setItem(COSName.XOBJECT, pageXObjects);
            page.setResources(new PDResources(resources));
            doc.save(out);
            bytes = out.toByteArray();
        }
        try (PDDocument read = Loader.loadPDF(bytes)) {
            assertThat(DocumentTextExtractor.decodedContentExceeds(read, 1_000)).isFalse();
            assertThat(DocumentTextExtractor.decodedContentExceeds(read, 20)).isTrue();
        }
    }

    static COSDictionary xobjects(String name, COSStream form) {
        COSDictionary xobjects = new COSDictionary();
        xobjects.setItem(COSName.getPDFName(name), form);
        COSDictionary resources = new COSDictionary();
        resources.setItem(COSName.XOBJECT, xobjects);
        return resources;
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
