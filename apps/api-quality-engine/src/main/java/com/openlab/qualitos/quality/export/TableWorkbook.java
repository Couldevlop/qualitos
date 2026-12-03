package com.openlab.qualitos.quality.export;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * Un tableau — des en-têtes, des lignes de texte — rendu en .xlsx.
 *
 * <p>Les classeurs du dépôt (demandes de changement, produit, relevés SPC) sont
 * chacun taillés pour LEUR contenu : ils figent les colonnes, fusionnent des
 * titres, colorent des seuils. Celui-ci ne sait rien du métier : on lui donne
 * des en-têtes et des lignes déjà mises en mots, et il rend des octets. C'est ce
 * qui permet à deux extractions à colonnes cochées — les écarts et ceux des
 * fournisseurs — de partager un seul rendu au lieu de le recopier.
 *
 * <p><b>TOUTE CELLULE EST ÉCRITE COMME TEXTE, jamais comme formule.</b> Un
 * intitulé d'écart qui commence par {@code =}, {@code +}, {@code -} ou
 * {@code @} est du texte saisi par quelqu'un ; rendu en formule, il
 * s'exécuterait à l'ouverture du fichier sur le poste du destinataire. Les
 * tableurs n'interprètent que la cellule dont le TYPE est formule, et
 * {@link Cell#setCellValue(String)} n'en produit jamais : la protection tient à
 * n'utiliser que lui, et c'est pourquoi ce classeur ne prend que des chaînes.
 *
 * <p>Ne lit aucune base et n'a aucune dépendance de cadre : il se teste sur un
 * tableau littéral.
 */
public final class TableWorkbook {

    /** Au-delà, une colonne cesse d'être lisible et le fichier devient lourd. */
    private static final int LARGEUR_MAX = 60 * 256;

    private TableWorkbook() {}

    /**
     * @param sheetName le nom de l'onglet, tel qu'il se lira dans le tableur
     * @param headers   les en-têtes, dans l'ordre des colonnes
     * @param rows      une liste par ligne, de la même longueur que {@code headers} ;
     *                  un élément nul s'écrit comme cellule vide
     * @throws IllegalArgumentException si les en-têtes sont vides, ou si une
     *                                  ligne n'a pas autant de cellules que
     *                                  d'en-têtes — une ligne décalée serait
     *                                  pire qu'une erreur : elle se lirait
     *                                  comme une donnée juste
     */
    public static byte[] build(String sheetName, List<String> headers, List<List<String>> rows) {
        if (headers == null || headers.isEmpty()) {
            throw new IllegalArgumentException("headers vides : un classeur sans colonne ne dit rien");
        }
        for (List<String> ligne : rows) {
            if (ligne.size() != headers.size()) {
                throw new IllegalArgumentException(
                        "ligne de " + ligne.size() + " cellules pour " + headers.size() + " colonnes");
            }
        }
        try (Workbook classeur = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet onglet = classeur.createSheet(sheetName);
            CellStyle styleEntete = styleEntete(classeur);

            Row entete = onglet.createRow(0);
            for (int c = 0; c < headers.size(); c++) {
                Cell cellule = entete.createCell(c);
                cellule.setCellValue(headers.get(c));
                cellule.setCellStyle(styleEntete);
            }

            int r = 1;
            for (List<String> ligne : rows) {
                Row row = onglet.createRow(r++);
                for (int c = 0; c < ligne.size(); c++) {
                    String valeur = ligne.get(c);
                    // RIEN plutot qu'une chaine vide : une cellule absente se
                    // trie et se filtre comme un vide, une chaine vide non.
                    if (valeur != null && !valeur.isEmpty()) {
                        row.createCell(c).setCellValue(valeur);
                    }
                }
            }

            // ON EXTRAIT POUR TRIER ET FILTRER : en-tetes figees et auto-filtre,
            // sinon le destinataire refait ce travail a la main.
            onglet.createFreezePane(0, 1);
            onglet.setAutoFilter(new CellRangeAddress(0, Math.max(0, rows.size()), 0, headers.size() - 1));
            for (int c = 0; c < headers.size(); c++) {
                onglet.autoSizeColumn(c);
                if (onglet.getColumnWidth(c) > LARGEUR_MAX) {
                    onglet.setColumnWidth(c, LARGEUR_MAX);
                }
            }

            classeur.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("ecriture du classeur impossible", e);
        }
    }

    private static CellStyle styleEntete(Workbook classeur) {
        CellStyle style = classeur.createCellStyle();
        Font gras = classeur.createFont();
        gras.setBold(true);
        style.setFont(gras);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setBorderBottom(BorderStyle.THIN);
        return style;
    }
}
