package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import java.util.List;

/**
 * Un refus qui S'ADRESSE AU DECLARANT, et qui nomme le geste qui le leve
 * (ADR 0148).
 *
 * <p><b>Pourquoi un type a part et non une {@code IllegalArgumentException} :</b>
 * le front n'affiche jamais le {@code detail} d'une erreur -- il y passerait des
 * noms de classes, des contraintes de base, des traces. Seul le canal declare
 * ({@code userMessage} et {@code reasons}) parvient a l'ecran. C'est le TYPE de
 * l'exception qui autorise l'affichage, pas l'inspection de son texte : une
 * {@code IllegalArgumentException} signale un appelant casse et reste muette,
 * celle-ci porte une consigne que le declarant peut suivre.
 */
public class RecurrenceDeclarationException extends RuntimeException {

    private final List<String> reasons;

    public RecurrenceDeclarationException(String message, List<String> reasons) {
        super(message);
        this.reasons = List.copyOf(reasons);
    }

    public List<String> reasons() {
        return reasons;
    }
}
