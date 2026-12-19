package com.openlab.qualitos.quality.airouting.domain;

/**
 * À qui appartient une clé de fournisseur d'IA (ADR 0169).
 *
 * <p>La portée est <b>explicite</b>, et non déduite d'un {@code tenant_id} nul :
 * pour l'isolation par la base (ADR 0086), une ligne sans client est une ligne
 * PARTAGÉE, visible de tous. Dire « plateforme » dans une colonne à part, et faire
 * vérifier par la base que la portée et le client concordent, empêche qu'une
 * ligne mal écrite devienne, sans que personne le voie, la clé de tout le monde.
 */
public enum AiKeyScope {

    /** Saisie par le super-administrateur : sert les clients qui n'ont pas la leur. */
    PLATFORM,

    /** Saisie par l'administrateur d'un client (« bring your own key ») : elle prime pour lui. */
    TENANT
}
