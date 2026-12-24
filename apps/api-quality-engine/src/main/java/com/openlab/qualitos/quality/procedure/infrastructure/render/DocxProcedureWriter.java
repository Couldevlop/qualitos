package com.openlab.qualitos.quality.procedure.infrastructure.render;

import com.openlab.qualitos.quality.procedure.application.RenderableProcedure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLabel;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Block;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Bullets;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Diagram;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Heading;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Para;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.SubHeading;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Table;
import com.openlab.qualitos.quality.procedure.infrastructure.render.ProcedureBlocks.Title;
import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.usermodel.Document;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFFooter;
import org.apache.poi.xwpf.usermodel.XWPFHeader;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblGrid;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblLayoutType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblWidth;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STFldCharType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblLayoutType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblWidth;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.List;

import static com.openlab.qualitos.quality.procedure.infrastructure.render.RenderText.nz;

/**
 * Le document Word de la procédure, avec la mise en forme de l'export de la maquette :
 * A4, marges, en-tête souligné de bleu, pied « Page n / total » en champs Word,
 * tableaux à largeur fixe et en-tête bleuté, schémas en images PNG.
 */
final class DocxProcedureWriter {

    /** Largeur utile d'un tableau, en vingtièmes de point. */
    static final int TABLE_WIDTH = 9900;
    private static final long MAX_CX = 6_264_000L;
    private static final long MAX_CY = 8_600_000L;
    private static final long EMU_PER_PX = 9525L;
    private static final String BORDER = "B8C2D0";

    byte[] write(RenderableProcedure p) throws IOException {
        try (XWPFDocument doc = new XWPFDocument()) {
            headerAndFooter(doc, PdfProcedureWriter.headerText(p), ProcedureLabel.PAGE.in(p.language()));
            pageSetup(doc);
            int pictures = 0;
            for (Block b : ProcedureBlocks.of(p)) {
                if (b instanceof Title t) {
                    par(doc, t.text(), 38, true, "0E2A4D", 60, 100, false);
                } else if (b instanceof Heading h) {
                    par(doc, h.text(), 26, true, "1B5FB8", 260, 60, false);
                } else if (b instanceof SubHeading h) {
                    par(doc, h.text(), 22, true, "0E2A4D", 140, 60, false);
                } else if (b instanceof Para pa) {
                    par(doc, pa.text(), pa.small() ? 15 : 21, false, pa.small() ? "5D6978" : null, 60, 60, true);
                } else if (b instanceof Bullets u) {
                    for (String item : u.items()) {
                        par(doc, "\u2022  " + nz(item), 21, false, null, 60, 60, false);
                    }
                } else if (b instanceof Diagram d) {
                    picture(doc, d.drawing(), ++pictures);
                } else if (b instanceof Table t) {
                    table(doc, t.cols(), t.rows());
                    par(doc, "", 21, false, null, 60, 60, false);
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.write(out);
            return out.toByteArray();
        }
    }

    private static void headerAndFooter(XWPFDocument doc, String header, String pageLabel) {
        XWPFHeader h = doc.createHeader(HeaderFooterType.DEFAULT);
        XWPFParagraph hp = h.getParagraphs().isEmpty() ? h.createParagraph() : h.getParagraphs().get(0);
        CTPPr ppr = hp.getCTP().isSetPPr() ? hp.getCTP().getPPr() : hp.getCTP().addNewPPr();
        CTBorder bottom = (ppr.isSetPBdr() ? ppr.getPBdr() : ppr.addNewPBdr()).addNewBottom();
        bottom.setVal(STBorder.SINGLE);
        bottom.setSz(BigInteger.valueOf(6));
        bottom.setSpace(BigInteger.ONE);
        bottom.setColor("1B5FB8");
        run(hp, header, 16, false, "5D6978");

        XWPFFooter f = doc.createFooter(HeaderFooterType.DEFAULT);
        XWPFParagraph fp = f.getParagraphs().isEmpty() ? f.createParagraph() : f.getParagraphs().get(0);
        fp.setAlignment(ParagraphAlignment.RIGHT);
        run(fp, pageLabel + " ", 16, false, null);
        field(fp, "PAGE");
        run(fp, " / ", 16, false, null);
        field(fp, "NUMPAGES");
    }

    /** Un champ Word ({@code PAGE}, {@code NUMPAGES}) que Word recalcule à l'ouverture. */
    private static void field(XWPFParagraph p, String instruction) {
        p.createRun().getCTR().addNewFldChar().setFldCharType(STFldCharType.BEGIN);
        XWPFRun code = p.createRun();
        code.setFontSize(8);
        code.getCTR().addNewInstrText().setStringValue(" " + instruction + " ");
        p.createRun().getCTR().addNewFldChar().setFldCharType(STFldCharType.SEPARATE);
        XWPFRun value = p.createRun();
        value.setFontSize(8);
        value.setText("1");
        p.createRun().getCTR().addNewFldChar().setFldCharType(STFldCharType.END);
    }

    private static void pageSetup(XWPFDocument doc) {
        CTSectPr sp = doc.getDocument().getBody().isSetSectPr()
                ? doc.getDocument().getBody().getSectPr() : doc.getDocument().getBody().addNewSectPr();
        CTPageSz sz = sp.isSetPgSz() ? sp.getPgSz() : sp.addNewPgSz();
        sz.setW(BigInteger.valueOf(11906));
        sz.setH(BigInteger.valueOf(16838));
        CTPageMar mar = sp.isSetPgMar() ? sp.getPgMar() : sp.addNewPgMar();
        mar.setTop(BigInteger.valueOf(1200));
        mar.setRight(BigInteger.valueOf(1000));
        mar.setBottom(BigInteger.valueOf(1100));
        mar.setLeft(BigInteger.valueOf(1000));
        mar.setHeader(BigInteger.valueOf(500));
        mar.setFooter(BigInteger.valueOf(500));
    }

    private static void par(XWPFDocument doc, String text, int halfPoints, boolean bold, String color,
                            int before, int after, boolean justify) {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingBefore(before);
        p.setSpacingAfter(after);
        if (justify) {
            p.setAlignment(ParagraphAlignment.BOTH);
        }
        run(p, text, halfPoints, bold, color);
    }

    private static void run(XWPFParagraph p, String text, int halfPoints, boolean bold, String color) {
        XWPFRun r = p.createRun();
        if (bold) {
            r.setBold(true);
        }
        if (color != null) {
            r.setColor(color);
        }
        r.setFontSize(halfPoints / 2.0);
        r.setText(RenderText.forXml(text));
    }

    private static void picture(XWPFDocument doc, Drawing d, int n) throws IOException {
        byte[] png = DiagramRasterizer.png(d);
        long cx = Math.min(MAX_CX, Math.round(d.width() * EMU_PER_PX));
        long cy = Math.round(cx * d.height() / d.width());
        if (cy > MAX_CY) {
            cx = Math.round((double) cx * MAX_CY / cy);
            cy = MAX_CY;
        }
        XWPFParagraph p = doc.createParagraph();
        p.setAlignment(ParagraphAlignment.CENTER);
        try {
            p.createRun().addPicture(new ByteArrayInputStream(png), Document.PICTURE_TYPE_PNG,
                    "img" + n + ".png", (int) cx, (int) cy);
        } catch (InvalidFormatException e) {
            throw new IOException("Sch\u00e9ma non int\u00e9grable au document Word", e);
        }
    }

    private static void table(XWPFDocument doc, List<String> cols, List<List<String>> rows) {
        int n = cols.size();
        if (n == 0) {
            return;
        }
        int w = TABLE_WIDTH / n;
        XWPFTable t = doc.createTable(rows.size() + 1, n);
        CTTblPr pr = t.getCTTbl().getTblPr() != null ? t.getCTTbl().getTblPr() : t.getCTTbl().addNewTblPr();
        CTTblWidth tw = pr.isSetTblW() ? pr.getTblW() : pr.addNewTblW();
        tw.setType(STTblWidth.DXA);
        tw.setW(BigInteger.valueOf(TABLE_WIDTH));
        CTTblLayoutType layout = pr.isSetTblLayout() ? pr.getTblLayout() : pr.addNewTblLayout();
        layout.setType(STTblLayoutType.FIXED);
        t.setTopBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, BORDER);
        t.setLeftBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, BORDER);
        t.setBottomBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, BORDER);
        t.setRightBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, BORDER);
        t.setInsideHBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, BORDER);
        t.setInsideVBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, BORDER);
        CTTblGrid grid = t.getCTTbl().getTblGrid() != null ? t.getCTTbl().getTblGrid() : t.getCTTbl().addNewTblGrid();
        while (grid.sizeOfGridColArray() > 0) {
            grid.removeGridCol(0);
        }
        for (int i = 0; i < n; i++) {
            grid.addNewGridCol().setW(BigInteger.valueOf(w));
        }
        for (int r = 0; r <= rows.size(); r++) {
            boolean header = r == 0;
            List<String> values = header ? cols : rows.get(r - 1);
            for (int k = 0; k < n; k++) {
                XWPFTableCell cell = t.getRow(r).getCell(k);
                CTTcPr tcPr = cell.getCTTc().isSetTcPr() ? cell.getCTTc().getTcPr() : cell.getCTTc().addNewTcPr();
                CTTblWidth cw = tcPr.isSetTcW() ? tcPr.getTcW() : tcPr.addNewTcW();
                cw.setType(STTblWidth.DXA);
                cw.setW(BigInteger.valueOf(w));
                if (header) {
                    cell.setColor("E7EEF8");
                }
                XWPFParagraph cp = cell.getParagraphs().get(0);
                cp.setSpacingBefore(30);
                cp.setSpacingAfter(30);
                run(cp, k < values.size() ? nz(values.get(k)) : "", 16, header, header ? "0E2A4D" : null);
            }
        }
    }
}
