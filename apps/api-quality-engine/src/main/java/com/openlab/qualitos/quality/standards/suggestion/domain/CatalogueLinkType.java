package com.openlab.qualitos.quality.standards.suggestion.domain;

/**
 * Les liens du catalogue de correspondances qui comptent pour une suggestion,
 * du plus fort au plus faible : l'ordre des constantes est celui de la force.
 *
 * <p>« Cite » ({@code REFERENCES}) n'y figure pas : une clause qui en cite une
 * autre ne la couvre pas, et ce lien n'appelle même pas la mention « trop faible ».
 */
public enum CatalogueLinkType {
    /** « Équivalente » : mêmes exigences. Ouvre une suggestion. */
    EQUIVALENT,
    /** « Couvre » : la clause d'origine couvre la clause cible. Ouvre une suggestion. */
    COVERS,
    /** « Liée » : recouvrement partiel, trop faible pour proposer une réutilisation. */
    RELATED;

    /** Le seul critère qui ouvre une suggestion : Équivalente ou Couvre. */
    public boolean opensASuggestion() {
        return this != RELATED;
    }
}
