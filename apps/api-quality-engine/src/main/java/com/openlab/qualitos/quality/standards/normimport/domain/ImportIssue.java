package com.openlab.qualitos.quality.standards.normimport.domain;

/**
 * Ce qui ne va pas dans le classeur, et où. Un code, pas une phrase : l'écran le dit dans la
 * langue de la personne.
 *
 * @param sheet  la feuille concernée
 * @param line   le numéro de ligne d'Excel, 0 si le défaut n'est pas sur une ligne
 * @param column le libellé de la colonne ou du champ, vide si aucun
 * @param value  la valeur en cause, abrégée, vide si aucune
 */
public record ImportIssue(Severity severity, Code code, String sheet, int line, String column, String value) {

    static final int MAX_VALUE = 80;

    public enum Severity { ERROR, WARNING }

    public enum Code {
        SHEET_MISSING,
        COLUMN_MISSING,
        VALUE_REQUIRED,
        VALUE_TOO_LONG,
        VALUE_UNKNOWN,
        CELL_IN_ERROR,
        DUPLICATE_REQUIREMENT,
        TITLE_MISMATCH,
        NO_REQUIREMENT,
        TOO_MANY_REQUIREMENTS,
        TEXT_TOO_LARGE,
        CODE_ALREADY_USED,
        /** Un code saisi en nombre : Excel a pu changer « 8.10 » en « 8.1 ». */
        NUMERIC_CODE
    }

    public ImportIssue {
        value = value.length() <= MAX_VALUE ? value : value.substring(0, MAX_VALUE) + "…";
    }

    static ImportIssue error(Code code, String sheet, int line, String column, String value) {
        return new ImportIssue(Severity.ERROR, code, sheet, line, column, value);
    }

    public static ImportIssue codeAlreadyUsed(String code) {
        return error(Code.CODE_ALREADY_USED, WorkbookLayout.IDENTITY_SHEET, 0,
                WorkbookLayout.IdentityField.CODE.label(), code);
    }

    public boolean blocking() {
        return severity == Severity.ERROR;
    }
}
