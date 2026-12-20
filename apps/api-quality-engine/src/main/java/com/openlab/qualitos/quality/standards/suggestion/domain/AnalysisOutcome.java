package com.openlab.qualitos.quality.standards.suggestion.domain;

/** Ce qu'une analyse de preuve a donné. */
public enum AnalysisOutcome {
    /** Au moins une suggestion attend une décision. */
    PROPOSED,
    /** Des clauses candidates existaient, l'IA n'a rien trouvé de recevable. */
    NOTHING_TO_PROPOSE,
    /** Le catalogue ne relie la clause à aucune clause d'une autre norme adoptée. */
    NO_CANDIDATE,
    /** La preuve n'est pas un document de la GED. */
    NOT_A_DOCUMENT,
    /** Le document n'a pas de version lisible (image, format, fichier retiré, texte vide). */
    DOCUMENT_UNREADABLE
}
