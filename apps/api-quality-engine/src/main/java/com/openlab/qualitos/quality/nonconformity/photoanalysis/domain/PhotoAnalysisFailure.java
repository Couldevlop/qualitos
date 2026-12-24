package com.openlab.qualitos.quality.nonconformity.photoanalysis.domain;

/** Pourquoi une lecture n'a pas abouti. */
public enum PhotoAnalysisFailure {
    /** Passerelle IA en panne, photo illisible au stockage. */
    ERROR,
    /** Le modèle a répondu hors du format demandé : rien n'est deviné. */
    UNUSABLE_ANSWER,
    /** Le client est épinglé sur un fournisseur externe : ses photos ne partent pas chez un tiers. */
    EXTERNAL_PROVIDER,
    /** Le modèle local installé ne lit pas les images. */
    MODEL_WITHOUT_IMAGES,
    /** Le fil de fond est plein. */
    SATURATED,
    /** Ce client occupe déjà ses places. */
    TENANT_BUSY,
    /** Encore en cours passé son échéance. */
    EXPIRED
}
