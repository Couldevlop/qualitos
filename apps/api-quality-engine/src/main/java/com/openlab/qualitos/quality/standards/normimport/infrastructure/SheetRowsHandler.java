package com.openlab.qualitos.quality.standards.normimport.infrastructure;

import com.openlab.qualitos.quality.standards.normimport.domain.RawCell;
import com.openlab.qualitos.quality.standards.normimport.domain.RawRow;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.model.SharedStrings;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Les lignes d'une feuille, lues au fil de l'eau. D'une formule, seul le résultat
 * qu'Excel a enregistré est retenu : rien n'est calculé ici.
 */
final class SheetRowsHandler extends DefaultHandler {

    /** Les colonnes au-delà ne sont pas lues : le classeur en compte neuf. */
    static final int MAX_COLUMNS = 50;
    /** Une cellule n'est pas gardée au-delà ; c'est déjà plus que toute longueur admise. */
    static final int MAX_CELL = 10_000;

    /** Assez de lignes ont été lues. */
    static final class EnoughRows extends SAXException {
        private static final long serialVersionUID = 1L;
    }

    private final SharedStrings strings;
    private final int maxRows;
    private final List<RawRow> rows = new ArrayList<>();
    private final StringBuilder value = new StringBuilder();
    private List<RawCell> cells = new ArrayList<>();
    private int line;
    private int column = -1;
    private String type;
    private boolean capturing;
    private boolean phonetic;

    SheetRowsHandler(SharedStrings strings, int maxRows) {
        this.strings = strings;
        this.maxRows = maxRows;
    }

    List<RawRow> rows() {
        return List.copyOf(rows);
    }

    @Override
    public void startElement(String uri, String name, String qName, Attributes attributes) {
        switch (name) {
            case "row" -> {
                String number = attributes.getValue("r");
                line = number == null ? line + 1 : Integer.parseInt(number);
                column = -1;
                cells = new ArrayList<>();
            }
            case "c" -> {
                String reference = attributes.getValue("r");
                column = reference == null ? column + 1 : new CellReference(reference).getCol();
                type = attributes.getValue("t");
                value.setLength(0);
            }
            case "rPh" -> phonetic = true;
            case "v", "t" -> capturing = !phonetic;
            default -> {
                // Mise en forme, formules : sans objet ici.
            }
        }
    }

    @Override
    public void characters(char[] chars, int start, int length) {
        if (capturing) {
            value.append(chars, start, Math.min(length, MAX_CELL - value.length()));
        }
    }

    @Override
    public void endElement(String uri, String name, String qName) throws SAXException {
        switch (name) {
            case "v", "t" -> capturing = false;
            case "rPh" -> phonetic = false;
            case "c" -> {
                if (column >= 0 && column < MAX_COLUMNS && !value.isEmpty()) {
                    while (cells.size() <= column) {
                        cells.add(RawCell.EMPTY);
                    }
                    cells.set(column, cell());
                }
            }
            case "row" -> {
                if (cells.stream().anyMatch(c -> !c.isBlank())) {
                    rows.add(new RawRow(line, cells));
                    if (rows.size() >= maxRows) {
                        throw new EnoughRows();
                    }
                }
            }
            default -> {
                // Rien à clore.
            }
        }
    }

    private RawCell cell() {
        String raw = value.toString();
        return switch (type == null ? "n" : type) {
            case "s" -> {
                String shared = strings.getItemAt(Integer.parseInt(raw.strip())).getString();
                yield text(shared.length() <= MAX_CELL ? shared : shared.substring(0, MAX_CELL));
            }
            case "e" -> new RawCell(raw, RawCell.Kind.ERROR);
            case "n" -> new RawCell(number(raw), RawCell.Kind.NUMBER);
            default -> text(raw);
        };
    }

    private static RawCell text(String value) {
        return new RawCell(value, RawCell.Kind.TEXT);
    }

    /** Excel enregistre 4.1 comme 4.0999999999999996 : on rend le nombre tel qu'il s'affiche. */
    private static String number(String raw) {
        try {
            BigDecimal shown = BigDecimal.valueOf(Double.parseDouble(raw)).stripTrailingZeros();
            return Math.abs(shown.scale()) > 20 ? raw : shown.toPlainString();
        } catch (NumberFormatException notANumber) {
            return raw;
        }
    }
}
