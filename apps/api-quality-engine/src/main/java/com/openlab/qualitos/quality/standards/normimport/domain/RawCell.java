package com.openlab.qualitos.quality.standards.normimport.domain;

/** Une cellule telle que le classeur la contient : son texte, et ce qu'Excel en dit. */
public record RawCell(String text, Kind kind) {

    public enum Kind { TEXT, NUMBER, ERROR }

    public static final RawCell EMPTY = new RawCell("", Kind.TEXT);

    public boolean isBlank() {
        return text.isBlank();
    }
}
