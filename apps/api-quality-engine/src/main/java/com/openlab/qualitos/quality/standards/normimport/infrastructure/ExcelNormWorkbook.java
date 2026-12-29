package com.openlab.qualitos.quality.standards.normimport.infrastructure;

import com.openlab.qualitos.quality.common.BoundedArchive;
import com.openlab.qualitos.quality.nonconformity.storage.UploadedBinaryGuard;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts;
import com.openlab.qualitos.quality.standards.normimport.application.UnreadableWorkbookException;
import com.openlab.qualitos.quality.standards.normimport.domain.RawRow;
import com.openlab.qualitos.quality.standards.normimport.domain.RawWorkbook;
import com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout;
import com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout.Column;
import com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout.IdentityField;
import org.apache.poi.openxml4j.exceptions.OpenXML4JException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.model.SharedStrings;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;

import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

import static com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout.normalize;

/**
 * Le classeur de l'import, en .xlsx.
 *
 * <p>La lecture se fait au fil de l'eau : charger tout le classeur bâtirait un objet par
 * cellule, y compris pour les feuilles que l'on ne lit pas. L'archive est bornée avant.
 */
@Component
public class ExcelNormWorkbook implements NormImportPorts.Workbook {

    static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    static final String HOWTO_SHEET = "Mode d'emploi";
    /** Une norme de deux mille exigences tient très largement dans ces bornes. */
    static final int MAX_BYTES = 5 * 1024 * 1024;
    static final long MAX_INFLATED_BYTES = 32L * 1024 * 1024;

    // ---------------------------------------------------------------- la lecture

    @Override
    public RawWorkbook read(byte[] content) {
        if (content.length > MAX_BYTES) {
            throw new UnreadableWorkbookException("Le fichier dépasse " + MAX_BYTES / (1024 * 1024) + " Mo");
        }
        if (!UploadedBinaryGuard.magicBytesMatch(XLSX, content)) {
            throw new UnreadableWorkbookException("Attendu un classeur Excel .xlsx");
        }
        try {
            BoundedArchive.require(content, MAX_INFLATED_BYTES);
            return readSheets(content);
        } catch (UnreadableWorkbookException refused) {
            throw refused;
        } catch (IOException | OpenXML4JException | SAXException | ParserConfigurationException
                 | RuntimeException unreadable) {
            throw new UnreadableWorkbookException("Ce classeur Excel n'a pas pu être lu", unreadable);
        }
    }

    private static RawWorkbook readSheets(byte[] content)
            throws IOException, OpenXML4JException, SAXException, ParserConfigurationException {
        List<RawRow> identity = List.of();
        List<RawRow> requirements = List.of();
        try (OPCPackage pkg = OPCPackage.open(new ByteArrayInputStream(content))) {
            SharedStrings strings = new ReadOnlySharedStringsTable(pkg, false);
            XSSFReader.SheetIterator sheets = (XSSFReader.SheetIterator) new XSSFReader(pkg).getSheetsData();
            while (sheets.hasNext()) {
                try (InputStream sheet = sheets.next()) {
                    String name = normalize(sheets.getSheetName());
                    if (name.equals(normalize(WorkbookLayout.IDENTITY_SHEET))) {
                        identity = rows(sheet, strings);
                    } else if (name.equals(normalize(WorkbookLayout.REQUIREMENTS_SHEET))) {
                        requirements = rows(sheet, strings);
                    }
                }
            }
            // Ouvert depuis la mémoire : rien à réécrire à la fermeture.
            pkg.revert();
        }
        return new RawWorkbook(identity, requirements);
    }

    /** L'en-tête, les exigences permises, et une de plus : de quoi constater le dépassement. */
    private static List<RawRow> rows(InputStream sheet, SharedStrings strings)
            throws IOException, SAXException, ParserConfigurationException {
        SheetRowsHandler handler = new SheetRowsHandler(strings, WorkbookLayout.MAX_REQUIREMENTS + 2);
        XMLReader reader = XMLHelper.newXMLReader();
        reader.setContentHandler(handler);
        try {
            reader.parse(new InputSource(sheet));
        } catch (SheetRowsHandler.EnoughRows enough) {
            // Les lignes suivantes ne changeraient pas le constat.
        }
        return handler.rows();
    }

    // ---------------------------------------------------------------- le modèle

    @Override
    public byte[] template() {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle header = book.createCellStyle();
            Font bold = book.createFont();
            bold.setBold(true);
            header.setFont(bold);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            // Au format Texte, « 8.10 » reste « 8.10 » : en nombre, Excel en ferait « 8.1 ».
            CellStyle text = book.createCellStyle();
            text.setDataFormat(book.createDataFormat().getFormat("@"));
            text.setWrapText(true);

            Sheet identity = book.createSheet(WorkbookLayout.IDENTITY_SHEET);
            for (IdentityField field : IdentityField.values()) {
                Row row = identity.createRow(field.ordinal());
                cell(row, 0, field.required() ? field.label() + " *" : field.label(), header);
                row.createCell(1).setCellStyle(text);
            }
            identity.setColumnWidth(0, 16 * 256);
            identity.setColumnWidth(1, 70 * 256);

            Sheet requirements = book.createSheet(WorkbookLayout.REQUIREMENTS_SHEET);
            Row titles = requirements.createRow(0);
            for (Column column : Column.values()) {
                cell(titles, column.ordinal(), column.label(), header);
                requirements.setDefaultColumnStyle(column.ordinal(), text);
                requirements.setColumnWidth(column.ordinal(), (column.maxLength() > 100 ? 45 : 18) * 256);
            }
            requirements.createFreezePane(0, 1);
            choices(requirements, Column.OBLIGATION, "Obligatoire", "Recommandé", "Facultatif");
            choices(requirements, Column.RISK, "Faible", "Moyen", "Élevé", "Critique");

            howTo(book, header, text);
            book.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Écriture du modèle d'import de norme", e);
        }
    }

    private static void choices(Sheet sheet, Column column, String... values) {
        DataValidationHelper helper = sheet.getDataValidationHelper();
        DataValidation validation = helper.createValidation(helper.createExplicitListConstraint(values),
                new CellRangeAddressList(1, WorkbookLayout.MAX_REQUIREMENTS, column.ordinal(), column.ordinal()));
        validation.setShowErrorBox(true);
        sheet.addValidationData(validation);
    }

    /** L'exemple est inventé : aucun texte d'une norme protégée n'a sa place ici. */
    private static void howTo(XSSFWorkbook book, CellStyle header, CellStyle text) {
        Sheet sheet = book.createSheet(HOWTO_SHEET);
        List<String> lines = List.of(
                "Un classeur décrit une seule norme. Cette feuille n'est pas lue à l'import.",
                "Feuille « Norme » : le code, le nom et la version sont obligatoires. Le code ne doit pas déjà "
                        + "exister dans votre catalogue.",
                "Feuille « Exigences » : une ligne par exigence, sans changer les titres des colonnes.",
                "Le titre d'une section ou d'une clause s'écrit à sa première ligne ; ensuite, il peut rester vide.",
                "Obligation : Obligatoire, Recommandé ou Facultatif. Risque si absente : Faible, Moyen, Élevé, "
                        + "Critique, ou vide.",
                "Gardez les colonnes de codes au format Texte : en nombre, Excel change 8.10 en 8.1.",
                "Au plus " + WorkbookLayout.MAX_REQUIREMENTS + " exigences par norme.",
                "Exemple, inventé :");
        for (int i = 0; i < lines.size(); i++) {
            sheet.createRow(i).createCell(0).setCellValue(lines.get(i));
        }
        Row titles = sheet.createRow(lines.size());
        Row example = sheet.createRow(lines.size() + 1);
        String[] values = {"4", "Organisation de l'atelier", "4.1", "Accueil", "4.1.1",
                "L'atelier présente les consignes à toute nouvelle personne avant sa première prise de poste.",
                "Obligatoire", "Fiche d'accueil signée", "Moyen"};
        for (Column column : Column.values()) {
            cell(titles, column.ordinal(), column.label(), header);
            cell(example, column.ordinal(), values[column.ordinal()], text);
            sheet.setColumnWidth(column.ordinal(), 26 * 256);
        }
    }

    private static void cell(Row row, int index, String value, CellStyle style) {
        org.apache.poi.ss.usermodel.Cell cell = row.createCell(index);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }
}
