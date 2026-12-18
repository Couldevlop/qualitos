package com.openlab.qualitos.quality.procedure.infrastructure.render;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * L'image PNG d'un schéma, pour le document Word. Le schéma est d'abord dessiné sur
 * une page PDF à sa taille, puis cette page est rastérisée par PDFBox : les glyphes
 * viennent des polices de PDFBox, jamais d'une police système que l'image
 * d'exécution n'aurait pas. Échelle 2, comme l'export de la maquette.
 */
final class DiagramRasterizer {

    static final float SCALE = 2f;

    private DiagramRasterizer() {
    }

    static byte[] png(Drawing d) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(new PDRectangle((float) d.width(), (float) d.height()));
            doc.addPage(page);
            PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                PdfDrawingPainter.paint(cs, d, 0, (float) d.height(), 1, regular, bold);
            }
            BufferedImage img = new PDFRenderer(doc).renderImage(0, SCALE, ImageType.RGB);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        }
    }
}
