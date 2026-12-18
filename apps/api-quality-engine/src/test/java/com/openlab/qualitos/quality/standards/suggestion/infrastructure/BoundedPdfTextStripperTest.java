package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.documentinterchange.markedcontent.PDPropertyList;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.color.PDColorSpace;
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceRGB;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.pattern.PDAbstractPattern;
import org.apache.pdfbox.pdmodel.graphics.pattern.PDShadingPattern;
import org.apache.pdfbox.pdmodel.graphics.shading.PDShading;
import org.apache.pdfbox.pdmodel.graphics.shading.PDShadingType2;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.font.PDType3CharProc;
import org.apache.pdfbox.pdmodel.font.PDType3Font;
import org.apache.pdfbox.pdmodel.graphics.form.PDTransparencyGroup;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.apache.pdfbox.util.Matrix;
import org.apache.pdfbox.util.Vector;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Les bornes posées sur chaque traitement de flux que l'extraction exécute : glyphe
 * Type3, apparence d'annotation, groupe de transparence. Chacun débite le budget
 * avant d'être traité, et un dépassement est retenu pour toute la suite de la passe.
 */
class BoundedPdfTextStripperTest {

    static COSStream stream(PDDocument doc, int bytes) throws IOException {
        COSStream s = doc.getDocument().createCOSStream();
        try (OutputStream out = s.createRawOutputStream()) {
            out.write(new byte[bytes]);
        }
        return s;
    }

    @Test
    void un_glyphe_type3_une_annotation_et_un_groupe_debitent_le_budget_avant_traitement() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            BoundedPdfTextStripper stripper = new BoundedPdfTextStripper(1_000, 10, Duration.ofMinutes(1));
            PDType3CharProc glyph = new PDType3CharProc(new PDType3Font(new COSDictionary()), stream(doc, 100));

            assertThatThrownBy(() -> stripper.processType3Stream(glyph, null))
                    .isInstanceOf(BoundedPdfTextStripper.LimitExceededException.class);
            assertThat(stripper.exceeded()).isNotNull();
            // Le dépassement retenu fait échouer aussitôt tout traitement suivant.
            assertThatThrownBy(() -> stripper.processAnnotation(null, new PDAppearanceStream(stream(doc, 1))))
                    .isSameAs(stripper.exceeded());
            assertThatThrownBy(() -> stripper.processTransparencyGroup(
                    new PDTransparencyGroup(new PDStream(stream(doc, 1)))))
                    .isSameAs(stripper.exceeded());
            assertThatThrownBy(() -> stripper.processOperator(
                    Operator.getOperator("q"), List.of()))
                    .isSameAs(stripper.exceeded());
        }
    }

    /**
     * L'extraction de texte de PDFBox 3.0.5 n'exécute ni les glyphes Type3 ni les
     * apparences d'annotation. Ce banc les fait exécuter comme le fait le rendu, pour
     * vérifier que la borne s'y applique si une version future les exécutait.
     */
    static final class Rendering extends BoundedPdfTextStripper {

        Rendering(long budget) {
            super(1_000, budget, Duration.ofMinutes(1));
        }

        @Override
        protected void showGlyph(Matrix matrix, PDFont font, int code, Vector displacement) throws IOException {
            if (font instanceof PDType3Font type3) {
                showType3Glyph(matrix, type3, code, displacement);
            }
            super.showGlyph(matrix, font, code, displacement);
        }

        @Override
        protected void endPage(PDPage page) throws IOException {
            for (PDAnnotation annotation : page.getAnnotations()) {
                showAnnotation(annotation);
            }
            super.endPage(page);
        }
    }

    static COSStream content(PDDocument doc, String text) throws IOException {
        COSStream s = doc.getDocument().createCOSStream();
        try (OutputStream out = s.createRawOutputStream()) {
            out.write(text.getBytes(StandardCharsets.US_ASCII));
        }
        return s;
    }

    static COSArray numbers(double... values) {
        COSArray a = new COSArray();
        for (double v : values) {
            a.add(new COSFloat((float) v));
        }
        return a;
    }

    /** Une page qui écrit un glyphe Type3, porte une annotation avec apparence, et appelle un groupe. */
    static PDDocument rich(int glyphBytes) throws IOException {
        PDDocument doc = new PDDocument();
        COSStream glyph = content(doc, "1000 0 d0\n" + "q Q\n".repeat(glyphBytes / 4));
        COSDictionary charProcs = new COSDictionary();
        charProcs.setItem(COSName.getPDFName("a"), glyph);
        COSDictionary encoding = new COSDictionary();
        encoding.setItem(COSName.TYPE, COSName.ENCODING);
        COSArray differences = new COSArray();
        differences.add(COSInteger.get(97));
        differences.add(COSName.getPDFName("a"));
        encoding.setItem(COSName.DIFFERENCES, differences);
        COSDictionary font = new COSDictionary();
        font.setItem(COSName.TYPE, COSName.FONT);
        font.setItem(COSName.SUBTYPE, COSName.TYPE3);
        font.setItem(COSName.FONT_BBOX, numbers(0, 0, 1000, 1000));
        font.setItem(COSName.FONT_MATRIX, numbers(0.001, 0, 0, 0.001, 0, 0));
        font.setItem(COSName.CHAR_PROCS, charProcs);
        font.setItem(COSName.ENCODING, encoding);
        font.setInt(COSName.FIRST_CHAR, 97);
        font.setInt(COSName.LAST_CHAR, 97);
        font.setItem(COSName.WIDTHS, numbers(1000));
        font.setItem(COSName.RESOURCES, new COSDictionary());

        COSStream group = content(doc, "q Q\n");
        group.setItem(COSName.TYPE, COSName.XOBJECT);
        group.setItem(COSName.SUBTYPE, COSName.FORM);
        group.setItem(COSName.BBOX, numbers(0, 0, 10, 10));
        COSDictionary transparency = new COSDictionary();
        transparency.setItem(COSName.S, COSName.TRANSPARENCY);
        group.setItem(COSName.GROUP, transparency);

        COSDictionary fonts = new COSDictionary();
        fonts.setItem(COSName.getPDFName("T3"), font);
        COSDictionary xobjects = new COSDictionary();
        xobjects.setItem(COSName.getPDFName("G"), group);
        COSDictionary resources = new COSDictionary();
        resources.setItem(COSName.FONT, fonts);
        resources.setItem(COSName.XOBJECT, xobjects);

        PDPage page = new PDPage();
        doc.addPage(page);
        page.setResources(new PDResources(resources));
        page.setContents(new PDStream(content(doc, "BT /T3 12 Tf 50 700 Td (a) Tj ET /G Do\n")));

        PDAppearanceStream appearance = new PDAppearanceStream(content(doc, "q Q\n"));
        appearance.setBBox(new PDRectangle(10, 10));
        COSDictionary ap = new COSDictionary();
        ap.setItem(COSName.N, appearance);
        COSDictionary annotation = new COSDictionary();
        annotation.setItem(COSName.TYPE, COSName.ANNOT);
        annotation.setItem(COSName.SUBTYPE, COSName.getPDFName("Square"));
        annotation.setItem(COSName.RECT, numbers(0, 0, 10, 10));
        annotation.setItem(COSName.AP, ap);
        page.getAnnotations().add(PDAnnotation.createAnnotation(annotation));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.save(out);
        doc.close();
        return Loader.loadPDF(out.toByteArray());
    }

    @Test
    void glyphe_type3_annotation_et_groupe_sont_traites_sous_la_borne() throws IOException {
        try (PDDocument doc = rich(16)) {
            Rendering stripper = new Rendering(1_000_000);
            stripper.writeText(doc, stripper.buffer);
            assertThat(stripper.exceeded()).isNull();
        }
        try (PDDocument doc = rich(200_000)) {
            Rendering stripper = new Rendering(100_000);
            assertThatThrownBy(() -> stripper.writeText(doc, stripper.buffer))
                    .isInstanceOf(BoundedPdfTextStripper.LimitExceededException.class);
            assertThat(stripper.exceeded()).as("glyphe Type3 au-delà du budget").isNotNull();
        }
    }

    static COSDictionary fontWithToUnicode(COSStream toUnicode) {
        COSDictionary font = new COSDictionary();
        font.setItem(COSName.TO_UNICODE, toUnicode);
        return font;
    }

    @Test
    void une_police_directe_se_compte_a_chaque_usage_une_police_indirecte_au_chargement() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            COSDictionary fonts = new COSDictionary();
            fonts.setItem(COSName.getPDFName("Indirect"), new COSObject(fontWithToUnicode(stream(doc, 1_000))));
            fonts.setItem(COSName.getPDFName("Direct"), fontWithToUnicode(stream(doc, 60)));
            COSDictionary type0 = new COSDictionary();
            type0.setItem(COSName.DESCENDANT_FONTS, new COSArray());
            fonts.setItem(COSName.getPDFName("Empty"), type0);
            COSDictionary descriptor = new COSDictionary();
            descriptor.setItem(COSName.FONT_FILE, stream(doc, 1));
            descriptor.setItem(COSName.FONT_FILE2, stream(doc, 1));
            descriptor.setItem(COSName.FONT_FILE3, stream(doc, 1));
            COSDictionary descendant = new COSDictionary();
            descendant.setItem(COSName.FONT_DESC, descriptor);
            COSArray descendants = new COSArray();
            descendants.add(descendant);
            COSDictionary composite = new COSDictionary();
            composite.setItem(COSName.DESCENDANT_FONTS, descendants);
            fonts.setItem(COSName.getPDFName("Composite"), composite);
            COSDictionary dictionary = new COSDictionary();
            dictionary.setItem(COSName.FONT, fonts);
            BoundedPdfTextStripper stripper = new BoundedPdfTextStripper(1_000, 150, Duration.ofMinutes(1));
            PDResources resources = new PDResources(dictionary, stripper.resourceCache());

            stripper.chargeFont(null, COSName.getPDFName("Direct"));
            stripper.chargeFont(new PDResources(), COSName.getPDFName("Direct"));
            stripper.chargeFont(resources, COSName.getPDFName("Missing"));
            stripper.chargeFont(resources, COSName.getPDFName("Empty"));
            stripper.chargeFont(resources, COSName.getPDFName("Composite"));
            // Indirecte : comptée par le cache, au chargement ; 1 000 octets dépasseraient le budget.
            stripper.chargeFont(resources, COSName.getPDFName("Indirect"));
            // Un Tf sans nom ne charge rien ; PDFBox l'écarte comme opérande manquant.
            stripper.processOperator(Operator.getOperator("Tf"), List.of());
            stripper.processOperator(Operator.getOperator("Tf"), List.of(COSInteger.ONE));
            stripper.processOperator(Operator.getOperator("zz"), List.of(COSName.getPDFName("Direct")));
            stripper.chargeFont(resources, COSName.getPDFName("Direct"));
            stripper.chargeFont(resources, COSName.getPDFName("Direct"));
            assertThat(stripper.exceeded()).isNull();
            assertThatThrownBy(() -> stripper.chargeFont(resources, COSName.getPDFName("Direct")))
                    .as("police directe rechargée à chaque usage")
                    .isInstanceOf(BoundedPdfTextStripper.LimitExceededException.class);
        }
    }

    @Test
    void une_police_indirecte_de_ressources_hors_du_cache_se_compte_a_chaque_tf() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            COSDictionary fonts = new COSDictionary();
            fonts.setItem(COSName.getPDFName("F1"), new COSObject(fontWithToUnicode(stream(doc, 60))));
            COSDictionary dictionary = new COSDictionary();
            dictionary.setItem(COSName.FONT, fonts);
            // Les ressources d'un formulaire construit sans le cache de comptage.
            PDFormXObject form = new PDFormXObject(new PDStream(stream(doc, 0)));
            form.setResources(new PDResources(dictionary));
            BoundedPdfTextStripper stripper = new BoundedPdfTextStripper(1_000, 150, Duration.ofMinutes(1));

            assertThat(form.getResources().getResourceCache()).isNull();
            stripper.chargeFont(form.getResources(), COSName.getPDFName("F1"));
            stripper.chargeFont(form.getResources(), COSName.getPDFName("F1"));
            assertThat(stripper.exceeded()).isNull();
            assertThatThrownBy(() -> stripper.chargeFont(form.getResources(), COSName.getPDFName("F1")))
                    .as("rechargée à chaque Tf, comptée à chaque Tf")
                    .isInstanceOf(BoundedPdfTextStripper.LimitExceededException.class);
        }
    }

    @Test
    void la_police_d_un_etat_graphique_se_compte_a_chaque_gs() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            COSArray setting = new COSArray();
            setting.add(new COSObject(fontWithToUnicode(stream(doc, 60))));
            setting.add(COSInteger.get(12));
            COSDictionary withFont = new COSDictionary();
            withFont.setItem(COSName.FONT, setting);
            COSDictionary withEmptyFont = new COSDictionary();
            withEmptyFont.setItem(COSName.FONT, new COSArray());
            COSDictionary states = new COSDictionary();
            states.setItem(COSName.getPDFName("GS1"), new COSObject(withFont));
            states.setItem(COSName.getPDFName("Plain"), new COSDictionary());
            states.setItem(COSName.getPDFName("Empty"), withEmptyFont);
            COSDictionary dictionary = new COSDictionary();
            dictionary.setItem(COSName.EXT_G_STATE, states);
            PDResources resources = new PDResources(dictionary);
            BoundedPdfTextStripper stripper = new BoundedPdfTextStripper(1_000, 150, Duration.ofMinutes(1));

            stripper.chargeStateFont(null, COSName.getPDFName("GS1"));
            stripper.chargeStateFont(new PDResources(), COSName.getPDFName("GS1"));
            stripper.chargeStateFont(resources, COSName.getPDFName("Missing"));
            stripper.chargeStateFont(resources, COSName.getPDFName("Plain"));
            stripper.chargeStateFont(resources, COSName.getPDFName("Empty"));
            stripper.chargeStateFont(resources, COSName.getPDFName("GS1"));
            stripper.chargeStateFont(resources, COSName.getPDFName("GS1"));
            assertThat(stripper.exceeded()).isNull();
            assertThatThrownBy(() -> stripper.chargeStateFont(resources, COSName.getPDFName("GS1")))
                    .as("police d'état graphique recréée à chaque gs")
                    .isInstanceOf(BoundedPdfTextStripper.LimitExceededException.class);
        }
    }

    @Test
    void le_cache_garde_chaque_ressource_et_compte_une_police_a_son_chargement() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            BoundedPdfTextStripper stripper = new BoundedPdfTextStripper(1_000, 150, Duration.ofMinutes(1));
            CountingResourceCache cache = stripper.resourceCache();
            COSObject font = new COSObject(fontWithToUnicode(stream(doc, 100)));
            PDFont loaded = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

            assertThat(cache.getFont(font)).as("absente : PDFBox va la charger, elle est comptée").isNull();
            cache.put(font, loaded);
            assertThat(cache.getFont(font)).as("gardée, plus comptée").isSameAs(loaded);
            assertThat(cache.getFont(new COSObject(COSInteger.ONE))).isNull();
            assertThat(stripper.exceeded()).isNull();
            assertThatThrownBy(() -> cache.getFont(new COSObject(fontWithToUnicode(stream(doc, 100)))))
                    .as("un chargement au-delà du budget est interrompu")
                    .isInstanceOf(UncheckedIOException.class)
                    .hasCauseInstanceOf(BoundedPdfTextStripper.LimitExceededException.class);

            COSObject key = new COSObject(new COSDictionary());
            PDColorSpace colorSpace = PDDeviceRGB.INSTANCE;
            PDExtendedGraphicsState state = new PDExtendedGraphicsState();
            PDShading shading = new PDShadingType2(new COSDictionary());
            PDAbstractPattern pattern = new PDShadingPattern();
            PDPropertyList properties = PDPropertyList.create(new COSDictionary());
            PDXObject xobject = new PDFormXObject(doc);
            cache.put(key, colorSpace);
            cache.put(key, state);
            cache.put(key, shading);
            cache.put(key, pattern);
            cache.put(key, properties);
            cache.put(key, xobject);
            assertThat(cache.getColorSpace(key)).isSameAs(colorSpace);
            assertThat(cache.getExtGState(key)).isSameAs(state);
            assertThat(cache.getShading(key)).isSameAs(shading);
            assertThat(cache.getPattern(key)).isSameAs(pattern);
            assertThat(cache.getProperties(key)).isSameAs(properties);
            assertThat(cache.getXObject(key)).isSameAs(xobject);
        }
    }

    @Test
    void un_flux_sous_le_budget_est_mesure_et_debite() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            BoundedPdfTextStripper stripper = new BoundedPdfTextStripper(1_000, 150, Duration.ofMinutes(1));
            COSStream s = stream(doc, 100);
            assertThat(stripper.decodedSize(s, 150)).isEqualTo(100);
            stripper.charge(s);
            assertThatThrownBy(() -> stripper.charge(s)).isInstanceOf(BoundedPdfTextStripper.LimitExceededException.class)
                    .hasMessageContaining("plafond");

            COSStream flate = doc.getDocument().createCOSStream();
            flate.setItem(COSName.FILTER, COSName.FLATE_DECODE);
            try (OutputStream out = flate.createOutputStream()) {
                out.write(new byte[1_000]);
            }
            BoundedPdfTextStripper late = new BoundedPdfTextStripper(1_000, 1_000_000, Duration.ZERO);
            assertThatThrownBy(() -> late.decodedSize(flate, 1_000_000))
                    .as("délai dépassé en cours de décompression")
                    .isSameAs(late.exceeded()).hasMessageContaining("délai");
        }
    }
}
