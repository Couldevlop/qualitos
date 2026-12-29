package com.openlab.qualitos.quality.standards.normimport.application;

/** L'import suppose que l'organisation atteste de son droit d'utiliser le texte. */
public class RightsNotConfirmedException extends RuntimeException {

    public RightsNotConfirmedException() {
        super("Confirmez que votre organisation a le droit d'utiliser le texte de cette norme");
    }
}
