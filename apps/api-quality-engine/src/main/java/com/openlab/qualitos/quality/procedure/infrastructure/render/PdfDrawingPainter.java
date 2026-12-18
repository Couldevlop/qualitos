package com.openlab.qualitos.quality.procedure.infrastructure.render;

import com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.Box;
import com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.Poly;
import com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.Rgb;
import com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.Text;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;

import java.io.IOException;
import java.util.List;

/**
 * Dessine un {@link Drawing} en vectoriel sur une page PDF. Aucune police système :
 * le texte passe par les polices standard de PDFBox, si bien que le rendu ne dépend
 * pas de ce que l'image d'exécution embarque (une JRE minimale n'a pas de fontconfig).
 */
final class PdfDrawingPainter {

    /** Constante de Bézier d'un quart de cercle. */
    private static final float K = 0.5522848f;
    /** La pointe de flèche de la maquette : 7 unités de marqueur pour un trait de 1,5. */
    private static final float ARROW_LENGTH = 10.5f;

    private PdfDrawingPainter() {
    }

    /**
     * @param ox    abscisse PDF du bord gauche du schéma
     * @param oyTop ordonnée PDF du bord haut du schéma
     * @param s     échelle (unités du schéma vers points PDF)
     */
    static void paint(PDPageContentStream cs, Drawing d, float ox, float oyTop, float s,
                      PDFont regular, PDFont bold) throws IOException {
        for (Drawing.Shape shape : d.shapes()) {
            if (shape instanceof Box b) {
                box(cs, b, ox, oyTop, s);
            } else if (shape instanceof Poly p) {
                poly(cs, p, ox, oyTop, s);
            } else if (shape instanceof Text t) {
                text(cs, t, ox, oyTop, s, t.bold() ? bold : regular);
            }
        }
    }

    private static void box(PDPageContentStream cs, Box b, float ox, float oyTop, float s) throws IOException {
        if (b.fill() == null && b.stroke() == null) {
            return;
        }
        float w = (float) b.w() * s;
        float h = (float) b.h() * s;
        float x0 = ox + (float) b.x() * s;
        float y1 = oyTop - (float) b.y() * s;
        float x1 = x0 + w;
        float y0 = y1 - h;
        float r = Math.min((float) b.radius() * s, Math.min(w / 2, h / 2));
        float k = K * r;
        colours(cs, b.fill(), b.stroke(), (float) b.strokeWidth() * s);
        if (r <= 0) {
            cs.addRect(x0, y0, w, h);
        } else if (b.topOnly()) {
            cs.moveTo(x0, y0);
            cs.lineTo(x1, y0);
            cs.lineTo(x1, y1 - r);
            cs.curveTo(x1, y1 - r + k, x1 - r + k, y1, x1 - r, y1);
            cs.lineTo(x0 + r, y1);
            cs.curveTo(x0 + r - k, y1, x0, y1 - r + k, x0, y1 - r);
            cs.closePath();
        } else {
            cs.moveTo(x0 + r, y0);
            cs.lineTo(x1 - r, y0);
            cs.curveTo(x1 - r + k, y0, x1, y0 + r - k, x1, y0 + r);
            cs.lineTo(x1, y1 - r);
            cs.curveTo(x1, y1 - r + k, x1 - r + k, y1, x1 - r, y1);
            cs.lineTo(x0 + r, y1);
            cs.curveTo(x0 + r - k, y1, x0, y1 - r + k, x0, y1 - r);
            cs.lineTo(x0, y0 + r);
            cs.curveTo(x0, y0 + r - k, x0 + r - k, y0, x0 + r, y0);
            cs.closePath();
        }
        finish(cs, b.fill() != null, b.stroke() != null);
    }

    private static void poly(PDPageContentStream cs, Poly p, float ox, float oyTop, float s) throws IOException {
        List<double[]> pts = p.points();
        if (pts.size() < 2 || (p.fill() == null && p.stroke() == null)) {
            return;
        }
        colours(cs, p.fill(), p.stroke(), (float) p.strokeWidth() * s);
        cs.moveTo(ox + (float) pts.get(0)[0] * s, oyTop - (float) pts.get(0)[1] * s);
        for (int i = 1; i < pts.size(); i++) {
            cs.lineTo(ox + (float) pts.get(i)[0] * s, oyTop - (float) pts.get(i)[1] * s);
        }
        if (p.closed()) {
            cs.closePath();
        }
        finish(cs, p.fill() != null && p.closed(), p.stroke() != null);
        if (p.arrow() && p.stroke() != null) {
            double[] a = pts.get(pts.size() - 2);
            double[] b = pts.get(pts.size() - 1);
            float ax = ox + (float) a[0] * s;
            float ay = oyTop - (float) a[1] * s;
            float bx = ox + (float) b[0] * s;
            float by = oyTop - (float) b[1] * s;
            float dx = bx - ax;
            float dy = by - ay;
            float len = (float) Math.hypot(dx, dy);
            if (len > 0) {
                float ux = dx / len;
                float uy = dy / len;
                float l = ARROW_LENGTH * s;
                float half = l / 2;
                float baseX = bx - ux * l;
                float baseY = by - uy * l;
                fill(cs, p.stroke());
                cs.moveTo(bx, by);
                cs.lineTo(baseX - uy * half, baseY + ux * half);
                cs.lineTo(baseX + uy * half, baseY - ux * half);
                cs.closePath();
                cs.fill();
            }
        }
    }

    private static void text(PDPageContentStream cs, Text t, float ox, float oyTop, float s, PDFont font)
            throws IOException {
        String txt = RenderText.forPdf(t.text());
        if (txt.isEmpty()) {
            return;
        }
        float size = (float) t.size() * s;
        float x = ox + (float) t.x() * s;
        if (t.centered()) {
            x -= RenderText.width(font, size, txt) / 2;
        }
        fill(cs, t.color());
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, oyTop - (float) t.baseline() * s);
        cs.showText(txt);
        cs.endText();
    }

    private static void colours(PDPageContentStream cs, Rgb fill, Rgb stroke, float width) throws IOException {
        if (fill != null) {
            fill(cs, fill);
        }
        if (stroke != null) {
            cs.setStrokingColor(stroke.r() / 255f, stroke.g() / 255f, stroke.b() / 255f);
            cs.setLineWidth(width);
        }
    }

    static void fill(PDPageContentStream cs, Rgb c) throws IOException {
        cs.setNonStrokingColor(c.r() / 255f, c.g() / 255f, c.b() / 255f);
    }

    private static void finish(PDPageContentStream cs, boolean fill, boolean stroke) throws IOException {
        if (fill && stroke) {
            cs.fillAndStroke();
        } else if (fill) {
            cs.fill();
        } else {
            cs.stroke();
        }
    }
}
