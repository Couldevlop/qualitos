package com.openlab.qualitos.quality.standards.suggestion.domain;

/** Pourquoi une analyse n'a pas abouti. Chacune appelle un geste différent. */
public enum AnalysisFailure {
    /** L'IA ou la lecture du document a échoué : relancer plus tard. */
    ERROR,
    /** Le fil de fond du moteur est plein : relancer dans quelques minutes. */
    SATURATED,
    /** Le client mène déjà toutes les analyses qu'il peut mener à la fois. */
    TENANT_BUSY,
    /** Restée en cours au-delà de son échéance (moteur redémarré pendant l'analyse). */
    EXPIRED
}
