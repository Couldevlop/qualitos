package com.openlab.qualitos.quality.capa.recurrencemeasure.domain;

/**
 * UNE RÉCIDIVE SE SITUE PAR RAPPORT À LA CLÔTURE DE LA CAPA, et c'est ce
 * partage qui décide du verdict d'efficacité.
 *
 * <p>Le jour retenu est celui où le produit de l'écart récidivant a été
 * FABRIQUÉ, non celui où le défaut a été constaté. Un défaut découvert en
 * décembre sur une pièce faite en mars ne dit rien de ce qui a été corrigé en
 * juin : la pièce existait déjà, avec son défaut, avant la correction. Le
 * confondre avec une récidive véritable déclarerait inefficaces des CAPA qui
 * ont tenu, et c'est le reproche qu'on entend le plus sur ces tableaux.
 */
public enum RecurrenceTiming {

    /**
     * Le produit a été fabriqué AVANT la clôture : la CAPA n'avait pas encore
     * pu agir sur lui. La récidive ne la met pas en cause.
     */
    BEFORE_CLOSURE,

    /**
     * Le produit a été fabriqué APRÈS la clôture : le problème est revenu sur
     * une production que la CAPA couvrait. Elle n'a pas tenu.
     */
    AFTER_CLOSURE
}
