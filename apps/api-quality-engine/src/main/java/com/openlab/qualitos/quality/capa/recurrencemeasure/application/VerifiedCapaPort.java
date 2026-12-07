package com.openlab.qualitos.quality.capa.recurrencemeasure.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Les CAPA dont l'efficacité a été répondue « oui », TOUS STATUTS CONFONDUS.
 *
 * <p>Tous statuts, et c'est la spécification qui le demande : un dossier
 * encore ouvert peut porter un « oui » prononcé sur une action, et c'est
 * justement celui-là qu'une récidive vient démentir. Ne lister que les dossiers
 * clos aurait caché les cas où la contradiction est la plus fraîche.
 */
public interface VerifiedCapaPort {

    /**
     * @param scope ce que le lecteur a le droit de voir : un lecteur restreint
     *              ne reçoit QUE les dossiers nés d'un écart qu'il a déclaré.
     *              Le filtre descend jusqu'à la requête — posé en mémoire après
     *              coup, il laisserait la base rendre les lignes.
     */
    List<VerifiedCapa> findAnsweredEffective(UUID tenantId, ReaderScope scope);

    /**
     * @param closedAt   la clôture, {@code null} si le dossier n'est pas clos.
     *                   Sans elle, aucune récidive ne se situe.
     * @param sourceNcId l'écart qui a ouvert le dossier ; {@code null} quand il
     *                   n'en a pas — un dossier né d'un audit ou d'un risque.
     */
    record VerifiedCapa(UUID id, String title, String status,
                        Instant closedAt, UUID sourceNcId,
                        String sourceNcReference, String sourceNcTitle) {
    }
}
