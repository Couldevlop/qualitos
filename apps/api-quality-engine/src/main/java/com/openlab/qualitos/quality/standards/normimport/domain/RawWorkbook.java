package com.openlab.qualitos.quality.standards.normimport.domain;

import java.util.List;

/** Les deux feuilles lues, sans interprétation. Une feuille absente ou vide n'a aucune ligne. */
public record RawWorkbook(List<RawRow> identity, List<RawRow> requirements) {

    public RawWorkbook {
        identity = List.copyOf(identity);
        requirements = List.copyOf(requirements);
    }
}
