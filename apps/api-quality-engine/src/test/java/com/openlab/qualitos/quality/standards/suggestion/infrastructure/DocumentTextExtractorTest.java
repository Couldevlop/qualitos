package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSInteger;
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
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;
import java.util.zip.DeflaterOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

    static byte[] deflate(byte[] data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (DeflaterOutputStream z = new DeflaterOutputStream(out)) {
            z.write(data);
        }
        return out.toByteArray();
    }

    /** Un PDF d'une page dont le contenu est ce flux, et dont les ressources portent ces formulaires. */
    static byte[] onePage(PDDocument doc, COSStream content, COSDictionary resources) throws IOException {
        PDPage page = new PDPage();
        doc.addPage(page);
        page.setContents(new PDStream(content));
        if (resources != null) {
            page.setResources(new PDResources(resources));
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.save(out);
        return out.toByteArray();
    }

    static COSStream form(PDDocument doc, byte[] content) throws IOException {
        COSStream form = raw(doc, content, null);
        form.setItem(COSName.TYPE, COSName.XOBJECT);
        form.setItem(COSName.SUBTYPE, COSName.FORM);
        return form;
    }

    static COSDictionary xobjects(String name, COSStream form) {
        COSDictionary xobjects = new COSDictionary();
        xobjects.setItem(COSName.getPDFName(name), form);
        COSDictionary resources = new COSDictionary();
        resources.setItem(COSName.XOBJECT, xobjects);
        return resources;
    }

    static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    static Optional<DocumentTextExtractor.Extracted> read(byte[] bytes) {
        return assertTimeoutPreemptively(Duration.ofSeconds(20),
                () -> DocumentTextExtractor.extract(DocumentTextExtractor.PDF, bytes, 25_000));
    }

    @Test
    void des_flate_imbriques_qui_se_decompressent_au_dela_du_plafond_rendent_le_fichier_illisible()
            throws IOException {
        byte[] bytes;
        try (PDDocument doc = new PDDocument()) {
            COSStream inner = inflating(doc, overBudgetMegabytes());
            byte[] once;
            try (InputStream in = inner.createRawInputStream()) {
                once = in.readAllBytes();
            }
            COSArray chain = new COSArray();
            chain.add(COSName.FLATE_DECODE);
            chain.add(COSName.FLATE_DECODE);
            bytes = onePage(doc, raw(doc, deflate(once), chain), null);
        }
        assertThat(bytes.length).isLessThan(1024 * 1024);
        assertThat(read(bytes)).isEmpty();
    }

    @Test
    void un_formulaire_appele_mille_fois_compte_mille_fois() throws IOException {
        byte[] body = ascii(" ".repeat(10_000));
        byte[] thousand;
        byte[] ten;
        try (PDDocument doc = new PDDocument()) {
            COSStream fm = form(doc, body);
            thousand = onePage(doc, raw(doc, ascii("/Fm1 Do\n".repeat(1_000)), null), xobjects("Fm1", fm));
        }
        try (PDDocument doc = new PDDocument()) {
            COSStream fm = form(doc, body);
            ten = onePage(doc, raw(doc, ascii("/Fm1 Do\n".repeat(10)), null), xobjects("Fm1", fm));
        }
        // Budget d'1 Mo : le flux de 10 Ko, compté une fois, y tiendrait mille fois.
        assertThat(DocumentTextExtractor.extract(DocumentTextExtractor.PDF, thousand, 25_000, 1_000_000,
                DocumentTextExtractor.MAX_EXTRACTION_TIME)).as("10 Ko × 1 000 usages").isEmpty();
        assertThat(DocumentTextExtractor.extract(DocumentTextExtractor.PDF, ten, 25_000, 1_000_000,
                DocumentTextExtractor.MAX_EXTRACTION_TIME)).as("10 Ko × 10 usages").isPresent();
    }

    @Test
    void une_imbrication_plus_profonde_que_la_borne_est_refusee() throws IOException {
        assertThat(read(nested(BoundedPdfTextStripper.MAX_NESTING + 5))).isEmpty();
        assertThat(read(nested(BoundedPdfTextStripper.MAX_NESTING - 2))).isPresent();
    }

    /** Une page qui appelle un formulaire, qui en appelle un autre, sur {@code levels} niveaux. */
    static byte[] nested(int levels) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            COSStream next = form(doc, ascii("q Q\n"));
            for (int i = 1; i < levels; i++) {
                COSStream outer = form(doc, ascii("/Fm Do\n"));
                outer.setItem(COSName.RESOURCES, xobjects("Fm", next));
                next = outer;
            }
            return onePage(doc, raw(doc, ascii("/Fm Do\n"), null), xobjects("Fm", next));
        }
    }

    @Test
    void un_filtre_non_admis_ou_un_delai_depasse_rend_le_fichier_illisible() throws IOException {
        byte[] dct;
        try (PDDocument doc = new PDDocument()) {
            dct = onePage(doc, raw(doc, new byte[]{1, 2, 3}, COSName.DCT_DECODE), null);
        }
        assertThat(read(dct)).isEmpty();

        byte[] plain = pdf("Revue de direction");
        assertThat(DocumentTextExtractor.extract(DocumentTextExtractor.PDF, plain, 25_000,
                DocumentTextExtractor.MAX_DECODED_CONTENT_BYTES, Duration.ZERO)).isEmpty();
        assertThat(DocumentTextExtractor.extract(DocumentTextExtractor.PDF, plain, 25_000,
                10, DocumentTextExtractor.MAX_EXTRACTION_TIME)).as("budget plus petit que la page").isEmpty();
    }

    @Test
    void une_chaine_de_filtres_admis_se_lit() throws IOException {
        byte[] bytes;
        try (PDDocument doc = new PDDocument()) {
            String content = "BT /F1 12 Tf 50 700 Td (Revue) Tj ET";
            byte[] hex = ascii(HexFormat.of().formatHex(deflate(ascii(content + " /Fm Do"))) + ">");
            COSArray chain = new COSArray();
            chain.add(COSName.ASCII_HEX_DECODE);
            chain.add(COSName.FLATE_DECODE);
            byte[] runLength = new byte[content.length() + 2];
            runLength[0] = (byte) (content.length() - 1);
            System.arraycopy(ascii(content), 0, runLength, 1, content.length());
            runLength[runLength.length - 1] = (byte) 128;
            COSStream fm = form(doc, new byte[0]);
            fm.setItem(COSName.FILTER, COSName.RUN_LENGTH_DECODE);
            try (OutputStream out = fm.createRawOutputStream()) {
                out.write(runLength);
            }
            bytes = onePage(doc, raw(doc, hex, chain), xobjects("Fm", fm));
        }
        assertThat(read(bytes)).isPresent();
    }

    /** Une page qui écrit avec la police {@code /F1}. */
    static byte[] withFont(PDDocument doc, COSDictionary font) throws IOException {
        COSDictionary fonts = new COSDictionary();
        fonts.setItem(COSName.getPDFName("F1"), font);
        COSDictionary resources = new COSDictionary();
        resources.setItem(COSName.FONT, fonts);
        return onePage(doc, raw(doc, ascii("BT /F1 12 Tf 50 700 Td (Revue) Tj ET"), null), resources);
    }

    @Test
    void une_police_dont_le_tounicode_se_decompresse_au_dela_du_plafond_rend_le_fichier_illisible()
            throws IOException {
        byte[] bytes;
        try (PDDocument doc = new PDDocument()) {
            COSDictionary font = new COSDictionary();
            font.setItem(COSName.TYPE, COSName.FONT);
            font.setItem(COSName.SUBTYPE, COSName.TYPE1);
            font.setName(COSName.BASE_FONT, "Helvetica");
            font.setItem(COSName.TO_UNICODE, inflating(doc, overBudgetMegabytes()));
            bytes = withFont(doc, font);
        }
        assertThat(bytes.length).isLessThan(1024 * 1024);
        assertThat(read(bytes)).isEmpty();
    }

    @Test
    void une_police_amenee_par_un_etat_graphique_compte_dans_le_plafond() throws IOException {
        byte[] bytes;
        try (PDDocument doc = new PDDocument()) {
            COSDictionary font = new COSDictionary();
            font.setItem(COSName.TYPE, COSName.FONT);
            font.setItem(COSName.SUBTYPE, COSName.TYPE1);
            font.setName(COSName.BASE_FONT, "Helvetica");
            font.setItem(COSName.TO_UNICODE, inflating(doc, overBudgetMegabytes()));
            COSArray setting = new COSArray();
            setting.add(font);
            setting.add(COSInteger.get(12));
            COSDictionary state = new COSDictionary();
            state.setItem(COSName.TYPE, COSName.EXT_G_STATE);
            state.setItem(COSName.FONT, setting);
            COSDictionary states = new COSDictionary();
            states.setItem(COSName.getPDFName("GS1"), state);
            COSDictionary resources = new COSDictionary();
            resources.setItem(COSName.EXT_G_STATE, states);
            bytes = onePage(doc, raw(doc, ascii("/GS1 gs BT 50 700 Td (Revue) Tj ET"), null), resources);
        }
        assertThat(bytes.length).isLessThan(1024 * 1024);
        assertThat(read(bytes)).isEmpty();
    }

    @Test
    void le_programme_de_la_police_descendante_d_une_type0_compte_dans_le_plafond() throws IOException {
        byte[] bytes;
        try (PDDocument doc = new PDDocument()) {
            COSDictionary descriptor = new COSDictionary();
            descriptor.setItem(COSName.TYPE, COSName.FONT_DESC);
            descriptor.setItem(COSName.FONT_FILE2, inflating(doc, overBudgetMegabytes()));
            COSDictionary descendant = new COSDictionary();
            descendant.setItem(COSName.TYPE, COSName.FONT);
            descendant.setItem(COSName.SUBTYPE, COSName.CID_FONT_TYPE2);
            descendant.setItem(COSName.FONT_DESC, descriptor);
            COSArray descendants = new COSArray();
            descendants.add(descendant);
            COSDictionary font = new COSDictionary();
            font.setItem(COSName.TYPE, COSName.FONT);
            font.setItem(COSName.SUBTYPE, COSName.TYPE0);
            font.setItem(COSName.ENCODING, COSName.IDENTITY_H);
            font.setItem(COSName.DESCENDANT_FONTS, descendants);
            bytes = withFont(doc, font);
        }
        assertThat(read(bytes)).isEmpty();
    }

    @Test
    void un_flux_flate_corrompu_ne_fait_pas_tomber_l_extraction() throws IOException {
        byte[] bytes;
        try (PDDocument doc = new PDDocument()) {
            bytes = onePage(doc, raw(doc, new byte[]{0x78, 0x01, 0x02, 0x03}, COSName.FLATE_DECODE), null);
        }
        assertThat(read(bytes)).isNotNull();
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

    @Test
    void un_docx_qui_grossit_au_dela_de_la_borne_n_est_pas_lu() throws Exception {
        byte[] bomb = archive(1, 200_000);
        assertThat(bomb.length).isLessThan(5_000);
        assertThatThrownBy(() -> DocumentTextExtractor.requireBoundedArchive(bomb, 100_000))
                .isInstanceOf(java.io.IOException.class);
        assertThat(DocumentTextExtractor.extract(DocumentTextExtractor.DOCX, bomb, 100, 100_000,
                DocumentTextExtractor.MAX_EXTRACTION_TIME)).isEmpty();
    }

    @Test
    void un_docx_aux_entrees_trop_nombreuses_n_est_pas_lu() throws Exception {
        byte[] crowded = archive(DocumentTextExtractor.MAX_ARCHIVE_ENTRIES + 1, 1);
        assertThatThrownBy(() -> DocumentTextExtractor.requireBoundedArchive(crowded, 1_000_000))
                .isInstanceOf(java.io.IOException.class);
    }

    @Test
    void un_docx_aux_balises_trop_nombreuses_n_est_pas_lu() throws Exception {
        byte[] nested = archive(1, DocumentTextExtractor.MAX_MARKUP + 1, (byte) '<');
        assertThatThrownBy(() -> DocumentTextExtractor.requireBoundedArchive(nested, Long.MAX_VALUE))
                .isInstanceOf(java.io.IOException.class).hasMessageContaining("balises");
    }

    @Test
    void une_archive_precedee_d_un_autre_marqueur_ne_contourne_pas_la_borne() throws Exception {
        byte[] bomb = archive(1, 200_000);
        byte[] prefixed = new byte[bomb.length + 4];
        prefixed[0] = 'P';
        prefixed[1] = 'K';
        prefixed[2] = '0';
        prefixed[3] = '0';
        System.arraycopy(bomb, 0, prefixed, 4, bomb.length);
        assertThatThrownBy(() -> DocumentTextExtractor.requireBoundedArchive(prefixed, 100_000))
                .isInstanceOf(java.io.IOException.class);
        assertThatThrownBy(() -> DocumentTextExtractor.requireBoundedArchive(new byte[]{1, 2, 3}, 100_000))
                .isInstanceOf(java.io.IOException.class);
    }

    private static byte[] archive(int entries, int size) throws java.io.IOException {
        return archive(entries, size, (byte) 0);
    }

    private static byte[] archive(int entries, int size, byte fill) throws java.io.IOException {
        byte[] content = new byte[size];
        java.util.Arrays.fill(content, fill);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(out)) {
            for (int i = 0; i < entries; i++) {
                zip.putNextEntry(new java.util.zip.ZipEntry("e" + i));
                zip.write(content);
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
