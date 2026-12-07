package com.openlab.qualitos.quality.capa;

/**
 * L'ÉCART RATTACHÉ À UN DOSSIER EST-IL ENCORE EN COURS ?
 *
 * <p>Déclaré par celui qui s'en sert — le service des preuves — et réalisé par
 * {@link CapaService}, seul à savoir par quels chemins un écart retrouve ses
 * dossiers. Sans ce port, le service des preuves aurait recopié ces chemins et
 * les deux copies auraient fini par diverger.
 *
 * <p>Ce qu'il sert : tant que l'écart se traite, sa preuve se dépose, même sur
 * un dossier déjà clos. Le dossier se ferme dès ses actions faites (ADR 0147)
 * alors que le D6 de l'écart, lui, reste à écrire.
 */
@FunctionalInterface
public interface OpenNonConformityPort {

    /**
     * @param dossier le dossier CAPA dont on cherche l'écart d'origine
     * @return vrai si au moins un écart rattaché n'est ni clos, ni annulé
     */
    boolean ecartEncoreEnCours(CapaCase dossier);
}
