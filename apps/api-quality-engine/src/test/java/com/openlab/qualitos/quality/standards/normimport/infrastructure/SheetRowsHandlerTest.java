package com.openlab.qualitos.quality.standards.normimport.infrastructure;

import com.openlab.qualitos.quality.standards.normimport.domain.RawRow;
import org.apache.poi.util.XMLHelper;
import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import java.io.StringReader;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Ce que d'autres outils qu'Excel écrivent : références absentes, texte dans la cellule, annotations. */
class SheetRowsHandlerTest {

    static List<RawRow> rows(String data) throws Exception {
        SheetRowsHandler handler = new SheetRowsHandler(null, 10);
        XMLReader reader = XMLHelper.newXMLReader();
        reader.setContentHandler(handler);
        reader.parse(new InputSource(new StringReader("<sheetData>" + data + "</sheetData>")));
        return handler.rows();
    }

    @Test
    void sans_reference_les_cellules_se_suivent() throws Exception {
        List<RawRow> rows = rows("<row><c t='inlineStr'><is><r><t>a</t></r><rPh><t>phon</t></rPh><r><t>b</t></r></is></c>"
                + "<c t='str'><v>c</v></c></row><row/><row><c><v>x1</v></c></row>");

        assertThat(rows).extracting(RawRow::line).containsExactly(1, 3);
        assertThat(rows.getFirst().at(0).text()).isEqualTo("ab");
        assertThat(rows.getFirst().at(1).text()).isEqualTo("c");
        assertThat(rows.get(1).at(0).text()).isEqualTo("x1");
    }

    @Test
    void une_cellule_demesuree_est_coupee() throws Exception {
        assertThat(rows("<row><c t='str'><v>" + "x".repeat(50_000) + "</v></c></row>").getFirst().at(0).text())
                .hasSize(SheetRowsHandler.MAX_CELL);
    }
}
