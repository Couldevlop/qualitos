package com.openlab.qualitos.quality.procedure.infrastructure.render;

import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.usermodel.Document;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STFldCharType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblLayoutType;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le moteur n'embarque que {@code poi-ooxml-lite} (les seuls modèles XML que la suite
 * de tests de POI exerce). Ce banc prouve que tout ce dont l'export Word a besoin y
 * est : bordure de paragraphe, champs de pied de page, trame de cellule, tableau à
 * largeur fixe, image, format de page. Une classe absente échouerait ici, et non à
 * la première exportation d'un client.
 */
class XwpfLiteSchemasTest {

    @Test
    void every_feature_of_the_word_export_is_available_in_the_lite_schemas() throws Exception {
        BufferedImage img = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(img, "png", png);

        byte[] bytes;
        try (XWPFDocument doc = new XWPFDocument()) {
            XWPFParagraph hp = doc.createHeader(HeaderFooterType.DEFAULT).createParagraph();
            CTBorder b = hp.getCTP().addNewPPr().addNewPBdr().addNewBottom();
            b.setVal(STBorder.SINGLE);
            b.setSz(BigInteger.valueOf(6));
            b.setColor("1B5FB8");
            XWPFParagraph fp = doc.createFooter(HeaderFooterType.DEFAULT).createParagraph();
            fp.createRun().getCTR().addNewFldChar().setFldCharType(STFldCharType.BEGIN);
            fp.createRun().getCTR().addNewInstrText().setStringValue(" NUMPAGES ");
            fp.createRun().getCTR().addNewFldChar().setFldCharType(STFldCharType.END);
            XWPFTable t = doc.createTable(1, 2);
            t.getCTTbl().getTblPr().addNewTblLayout().setType(STTblLayoutType.FIXED);
            t.getRow(0).getCell(0).setColor("E7EEF8");
            t.setInsideVBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, "B8C2D0");
            doc.createParagraph().createRun().addPicture(new ByteArrayInputStream(png.toByteArray()),
                    Document.PICTURE_TYPE_PNG, "img.png", 9525 * 4, 9525 * 4);
            CTSectPr sp = doc.getDocument().getBody().isSetSectPr()
                    ? doc.getDocument().getBody().getSectPr() : doc.getDocument().getBody().addNewSectPr();
            sp.addNewPgSz().setW(BigInteger.valueOf(11906));
            sp.addNewPgMar().setTop(BigInteger.valueOf(1200));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.write(out);
            bytes = out.toByteArray();
        }
        try (XWPFDocument back = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            assertThat(back.getAllPictures()).hasSize(1);
            assertThat(back.getFooterList().get(0)._getHdrFtr().xmlText()).contains("NUMPAGES");
            assertThat(back.getTables().get(0).getRow(0).getCell(0).getColor()).isEqualTo("E7EEF8");
        }
    }
}
