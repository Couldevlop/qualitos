package com.openlab.qualitos.quality.dmaic.resolution.domain;

/**
 * La nature d'une action de la fiche, telle que le dossier CAPA la porte.
 *
 * <p>Recopiée sur la ligne pour que le rapport client reste lisible sans le
 * dossier ; quand le dossier existe, c'est sa nature qui fait foi, et la fiche
 * s'y réaligne à la lecture. Les mêmes valeurs que {@code CapaActionType},
 * déclarées ici pour que la fiche ne dépende pas du module CAPA.
 */
public enum ActionNature {

    /** Contient l'effet sans toucher à la cause : trier un lot, arrêter une ligne. */
    CONTAINMENT,

    /** Supprime la cause d'un écart survenu. */
    CORRECTIVE,

    /** Supprime la cause d'un écart qui n'est pas encore survenu. */
    PREVENTIVE
}
