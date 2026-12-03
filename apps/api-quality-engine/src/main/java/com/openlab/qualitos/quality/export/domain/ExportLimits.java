package com.openlab.qualitos.quality.export.domain;

import java.util.List;

/**
 * CE QU'UNE EXTRACTION NE DÉPASSE PAS.
 *
 * <p>La borne n'est pas du confort : un classeur de cent mille lignes se
 * construit entièrement en mémoire avant d'être rendu, et quelques demandes
 * simultanées suffiraient à épuiser le tas du service. Une extraction est de
 * surcroît une lecture que n'importe quel compte autorisé peut relancer en
 * boucle.
 *
 * <p>Partagée, et non recopiée par module : une borne corrigée d'un côté et
 * oubliée de l'autre laisserait la seconde extraction sans garde.
 */
public final class ExportLimits {

    /** Au-delà, on refuse plutôt que de rendre un fichier tronqué. */
    public static final int MAX_LIGNES = 20_000;

    private ExportLimits() {
    }

    /**
     * Refuse si la lecture a dépassé la borne.
     *
     * <p>À appeler avec UNE LIGNE DE PLUS que la borne demandée à la lecture :
     * c'est la seule façon de distinguer « exactement vingt mille » — qu'on
     * extrait — de « il y en a plus » — qu'on refuse. Compter d'abord par une
     * requête séparée laisserait le registre changer entre le comptage et la
     * lecture.
     *
     * @param lues  le nombre de lignes effectivement lues
     * @param sujet ce qu'on extrait, au pluriel : « écarts », « écarts
     *              fournisseurs ». Le refus NOMME LE GESTE qui le lève.
     */
    public static void refuseSiTropDeLignes(int lues, String sujet) {
        if (lues > MAX_LIGNES) {
            throw new ExportRefusedException(
                    "Trop d'" + sujet + " a extraire.",
                    List.of("Cette extraction depasse " + MAX_LIGNES + " lignes. "
                            + "Restreignez la liste -- par statut, par gravite ou par "
                            + "periode -- puis relancez l'extraction."));
        }
    }
}
