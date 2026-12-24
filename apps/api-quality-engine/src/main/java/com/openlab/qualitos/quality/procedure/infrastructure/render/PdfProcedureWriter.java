package com.openlab.qualitos.quality.procedure.infrastructure.render;

import com.openlab.qualitos.quality.procedure.application.RenderableProcedure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLabel;
import com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.Rgb;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Block;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Bullets;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Diagram;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Heading;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Para;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.SubHeading;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Table;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Title;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static com.openlab.qualitos.quality.procedure.infrastructure.render.RenderText.nz;

/**
 * Le PDF de la procédure, mis en page comme l'export de la maquette : A4, marges de
 * 40 points, titres bleus, tableaux à en-tête bleuté, schémas vectoriels, et sur
 * chaque page un en-tête (organisation, code, version, titre, mention de brouillon)
 * et un pied « Page i / n ».
 */
final class PdfProcedureWriter {

    static final float MARGIN = 40f;
    private static final Rgb INK = new Rgb(22, 32, 46);
    private static final Rgb NAVY = new Rgb(14, 42, 77);
    private static final Rgb BLUE = new Rgb(27, 95, 184);
    private static final Rgb MUTED = new Rgb(93, 105, 120);
    private static final Rgb HEAD_FILL = new Rgb(231, 238, 248);
    private static final Rgb CELL_RULE = new Rgb(184, 194, 208);

    byte[] write(RenderableProcedure p) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            Layout layout = new Layout(doc, regular, bold);
            try {
                for (Block b : ProcedureBlocks.of(p)) {
                    layout.add(b);
                }
            } finally {
                layout.close();
            }
            stamp(doc, regular, headerText(p), ProcedureLabel.PAGE.in(p.language()));
            doc.getDocumentInformation().setTitle(RenderText.forPdf(
                    ProcedureLabel.PROCEDURE.in(p.language()) + nz(p.titre())));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }
    }

    /** L'en-tête de page, commun au PDF et au Word ; un brouillon le dit sur chaque page. */
    static String headerText(RenderableProcedure p) {
        return nz(p.organisation()) + "  \u00b7  " + nz(p.code()) + "  \u00b7  "
                + ProcedureLabel.VERSION.in(p.language()) + " " + nz(p.version())
                + "  \u00b7  " + nz(p.titre()) + (p.approved() ? "" : "  \u00b7  "
                + ProcedureLabel.NON_APPROUVE.in(p.language()));
    }

    private static void stamp(PDDocument doc, PDFont font, String header, String pageLabel)
            throws IOException {
        int n = doc.getNumberOfPages();
        for (int i = 0; i < n; i++) {
            PDPage page = doc.getPage(i);
            float w = page.getMediaBox().getWidth();
            float h = page.getMediaBox().getHeight();
            try (PDPageContentStream cs = new PDPageContentStream(doc, page,
                    PDPageContentStream.AppendMode.APPEND, true, true)) {
                PdfDrawingPainter.fill(cs, MUTED);
                show(cs, font, 7.5f, MARGIN, h - 28, fit(RenderText.forPdf(header), font, 7.5f, w - 2 * MARGIN));
                String num = pageLabel + " " + (i + 1) + " / " + n;
                show(cs, font, 7.5f, w - MARGIN - RenderText.width(font, 7.5f, num), 22, num);
                cs.setStrokingColor(BLUE.r() / 255f, BLUE.g() / 255f, BLUE.b() / 255f);
                cs.setLineWidth(0.6f);
                cs.moveTo(MARGIN, h - 33);
                cs.lineTo(w - MARGIN, h - 33);
                cs.stroke();
            }
        }
    }

    /** Un en-tête trop long est raccourci plutôt que de déborder de la page. */
    static String fit(String s, PDFont font, float size, float max) throws IOException {
        if (RenderText.width(font, size, s) <= max) {
            return s;
        }
        String t = s;
        while (t.length() > 1 && RenderText.width(font, size, t + "...") > max) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "...";
    }

    private static void show(PDPageContentStream cs, PDFont font, float size, float x, float y, String text)
            throws IOException {
        if (text.isEmpty()) {
            return;
        }
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
    }

    /** La mise en page, du haut vers le bas, comme la maquette : {@code y} se lit depuis le haut. */
    private static final class Layout {

        private final PDDocument doc;
        private final PDFont regular;
        private final PDFont bold;
        private final float pw = PDRectangle.A4.getWidth();
        private final float ph = PDRectangle.A4.getHeight();
        private PDPageContentStream cs;
        private float y;

        Layout(PDDocument doc, PDFont regular, PDFont bold) throws IOException {
            this.doc = doc;
            this.regular = regular;
            this.bold = bold;
            newPage();
        }

        void newPage() throws IOException {
            close();
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            cs = new PDPageContentStream(doc, page);
            y = MARGIN + 10;
        }

        void close() throws IOException {
            if (cs != null) {
                cs.close();
                cs = null;
            }
        }

        void need(float h) throws IOException {
            if (y + h > ph - MARGIN - 10) {
                newPage();
            }
        }

        void add(Block b) throws IOException {
            if (b instanceof Title t) {
                text(t.text(), 18, true, NAVY);
                y += 4;
            } else if (b instanceof Heading hd) {
                y += 8;
                need(34);
                text(hd.text(), 12.5f, true, BLUE);
                y += 2;
            } else if (b instanceof SubHeading sh) {
                y += 3;
                need(26);
                text(sh.text(), 10, true, NAVY);
            } else if (b instanceof Para pa) {
                text(pa.text(), pa.small() ? 7.5f : 9.5f, false, pa.small() ? MUTED : INK);
                y += 3;
            } else if (b instanceof Bullets u) {
                for (String item : u.items()) {
                    text("- " + nz(item), 9.5f, false, INK);
                }
            } else if (b instanceof Diagram d) {
                image(d.drawing());
            } else if (b instanceof Table t) {
                table(t);
            }
        }

        private void text(String s, float size, boolean isBold, Rgb color) throws IOException {
            PDFont f = isBold ? bold : regular;
            for (String line : RenderText.wrapWidth(RenderText.forPdf(s), f, size, pw - 2 * MARGIN)) {
                need(size + 4);
                PdfDrawingPainter.fill(cs, color);
                show(cs, f, size, MARGIN, ph - (y + size), line);
                y += size * 1.3f;
            }
        }

        private void table(Table t) throws IOException {
            if (t.cols().isEmpty()) {
                return;
            }
            float cw = (pw - 2 * MARGIN) / t.cols().size();
            row(t.cols(), cw, true);
            for (List<String> r : t.rows()) {
                row(r, cw, false);
            }
            y += 4;
        }

        private void row(List<String> cells, float cw, boolean header) throws IOException {
            PDFont f = header ? bold : regular;
            List<List<String>> lines = new ArrayList<>();
            int max = 1;
            for (String c : cells) {
                List<String> l = RenderText.wrapWidth(RenderText.forPdf(c), f, 8, cw - 8);
                lines.add(l);
                max = Math.max(max, l.size());
            }
            float h = max * 10.4f + 8;
            need(h);
            float top = ph - y;
            if (header) {
                PdfDrawingPainter.fill(cs, HEAD_FILL);
                cs.addRect(MARGIN, top - h, pw - 2 * MARGIN, h);
                cs.fill();
            }
            cs.setStrokingColor(CELL_RULE.r() / 255f, CELL_RULE.g() / 255f, CELL_RULE.b() / 255f);
            cs.setLineWidth(0.5f);
            for (int i = 0; i < cells.size(); i++) {
                cs.addRect(MARGIN + i * cw, top - h, cw, h);
            }
            cs.stroke();
            PdfDrawingPainter.fill(cs, header ? NAVY : INK);
            for (int i = 0; i < lines.size(); i++) {
                List<String> l = lines.get(i);
                for (int k = 0; k < l.size(); k++) {
                    show(cs, f, 8, MARGIN + i * cw + 4, top - 9.5f - k * 10.4f, l.get(k));
                }
            }
            y += h;
        }

        private void image(Drawing d) throws IOException {
            float avail = pw - 2 * MARGIN;
            float w = (float) Math.min(avail, d.width() * .75);
            float h = (float) (w * d.height() / d.width());
            float maxH = ph - 2 * MARGIN - 20;
            if (h > maxH) {
                h = maxH;
                w = (float) (h * d.width() / d.height());
            }
            need(h);
            PdfDrawingPainter.paint(cs, d, MARGIN + (avail - w) / 2, ph - y, (float) (w / d.width()), regular, bold);
            y += h + 8;
        }
    }
}
