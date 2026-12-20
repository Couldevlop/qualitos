package com.openlab.qualitos.quality.storyboard.domain;

/** Aucun indicateur choisi, ou plus qu'un storyboard n'accepte de lignes. */
public class InvalidKpiSelectionException extends RuntimeException {

    public InvalidKpiSelectionException(int max) {
        super("Choisissez entre 1 et " + max + " indicateurs");
    }
}
