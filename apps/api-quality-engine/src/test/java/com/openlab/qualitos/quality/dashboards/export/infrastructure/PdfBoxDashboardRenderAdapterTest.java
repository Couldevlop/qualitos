package com.openlab.qualitos.quality.dashboards.export.infrastructure;

import com.openlab.qualitos.quality.dashboards.export.domain.DashboardExportModel;
import com.openlab.qualitos.quality.dashboards.export.domain.PartnerCoBranding;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PdfBoxDashboardRenderAdapterTest {

    final PdfBoxDashboardRenderAdapter adapter = new PdfBoxDashboardRenderAdapter();

    DashboardExportModel model(List<DashboardExportModel.Widget> widgets) {
        return new DashboardExportModel(
                "Tableau Qualité Exécutif", "11111111-1111-1111-1111-111111111111",
                "22222222-2222-2222-2222-222222222222",
                Instant.parse("2026-06-22T08:30:00Z"),
                widgets, "abcDEF012345_-xy");
    }

    @Test
    void render_producesNonEmptyParsablePdf() throws Exception {
        byte[] pdf = adapter.render(model(List.of(
                new DashboardExportModel.Widget("CAPA closure", "kpi",
                        List.of("Cible: 30 j", "Réalisé: 24 j")),
                new DashboardExportModel.Widget("NC trend", "line", List.of("Mars: 12", "Avril: 9")))),
                "https://app.qualitos.io/api/v1/dashboards/public/exports/abcDEF012345_-xy/verify");

        assertThat(pdf).isNotEmpty();
        // PDF magic header.
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isEqualTo(1);
        }
    }

    @Test
    void render_emptyWidgets_stillProducesPdf() throws Exception {
        byte[] pdf = adapter.render(model(List.of()), "https://x/verify");
        assertThat(pdf).isNotEmpty();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isEqualTo(1);
        }
    }

    @Test
    void render_manyWidgets_clampsToSinglePageWithoutCrash() throws Exception {
        var widgets = new java.util.ArrayList<DashboardExportModel.Widget>();
        for (int i = 0; i < 60; i++) {
            widgets.add(new DashboardExportModel.Widget("Widget " + i, "bar",
                    List.of("ligne a", "ligne b", "ligne c")));
        }
        byte[] pdf = adapter.render(model(widgets), "https://x/verify");
        assertThat(pdf).isNotEmpty();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isEqualTo(1);
        }
    }

    // ---- partner firm co-branding (ADR 0160) ----

    static byte[] image(String format) throws Exception {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(240, 80,
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(new java.awt.Color(0x1A, 0x3D, 0x7C));
        g.fillRect(0, 0, 240, 80);
        g.dispose();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(img, format, out);
        return out.toByteArray();
    }

    DashboardExportModel coBranded(PartnerCoBranding partner) {
        return new DashboardExportModel("Tableau Qualité Exécutif", "11111111-1111-1111-1111-111111111111",
                "22222222-2222-2222-2222-222222222222", Instant.parse("2026-12-12T08:30:00Z"),
                List.of(), "abcDEF012345_-xy", partner);
    }

    static int images(PDDocument doc) throws Exception {
        int n = 0;
        var resources = doc.getPage(0).getResources();
        for (var name : resources.getXObjectNames()) {
            if (resources.isImageXObject(name)) n++;
        }
        return n;
    }

    static String text(PDDocument doc) throws Exception {
        return new org.apache.pdfbox.text.PDFTextStripper().getText(doc);
    }

    @Test
    void render_partnerBrand_addsTheFirmAndItsLogo_andKeepsTheReportsOwnIdentity() throws Exception {
        for (String[] f : new String[][]{{"png", "image/png"}, {"jpg", "image/jpeg"}}) {
            byte[] pdf = adapter.render(coBranded(new PartnerCoBranding("Cabinet Alpha", "#1A3D7C", f[1],
                    image(f[0]))), "https://x/verify");
            try (PDDocument doc = Loader.loadPDF(pdf)) {
                String t = text(doc);
                assertThat(t).contains("Rapport etabli par le cabinet").contains("Cabinet Alpha")
                        .contains("pour le compte du client");
                // The report's own title and the client's metadata are still there.
                assertThat(t).contains("Tableau Qualit").contains("11111111-1111-1111-1111-111111111111");
                // QR + partner logo.
                assertThat(images(doc)).as(f[1]).isEqualTo(2);
            }
        }
    }

    @Test
    void render_partnerBrandWithoutLogoNorColour_namesTheFirmOnly() throws Exception {
        byte[] pdf = adapter.render(coBranded(new PartnerCoBranding("Cabinet Beta", null, null, null)),
                "https://x/verify");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(text(doc)).contains("Cabinet Beta");
            assertThat(images(doc)).isEqualTo(1);
        }
    }

    @Test
    void render_unreadablePartnerLogo_doesNotSinkTheReport() throws Exception {
        byte[] pdf = adapter.render(coBranded(new PartnerCoBranding("Cabinet Gamma", "#7A1C1C", "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 1, 2, 3})), "https://x/verify");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(text(doc)).contains("Cabinet Gamma");
            assertThat(images(doc)).isEqualTo(1);
        }
    }

    @Test
    void render_withoutPartnerBrand_hasNoPartnerBand() throws Exception {
        byte[] pdf = adapter.render(model(List.of()), "https://x/verify");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(text(doc)).doesNotContain("Rapport etabli par le cabinet");
        }
    }
}
