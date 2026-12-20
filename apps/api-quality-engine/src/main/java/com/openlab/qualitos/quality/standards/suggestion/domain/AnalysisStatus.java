package com.openlab.qualitos.quality.standards.suggestion.domain;

/** L'état d'une analyse menée en arrière-plan. */
public enum AnalysisStatus {
    /** L'IA lit le document ; l'écran attend. */
    RUNNING,
    /** L'analyse a abouti : son résultat est connu. */
    DONE,
    /** L'analyse n'a pas abouti : la raison est dite. */
    FAILED
}
