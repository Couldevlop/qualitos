package com.openlab.qualitos.quality.standards.normimport.domain;

import java.util.List;

/** Une ligne non vide du classeur, avec le numéro qu'Excel lui donne. */
public record RawRow(int line, List<RawCell> cells) {

    public RawRow {
        cells = List.copyOf(cells);
    }

    public RawCell at(int index) {
        return index < 0 || index >= cells.size() ? RawCell.EMPTY : cells.get(index);
    }
}
