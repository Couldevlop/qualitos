package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Le temoignage d'un declarant : <b>cet ecart repete celui-la</b>.
 *
 * <p><b>Pourquoi le declarant et l'instant sont dans le lien</b> et non
 * deduits : ce lien decidera, au lot suivant, qu'une CAPA a echoue. Une
 * conclusion de cette portee se rattache a quelqu'un -- c'est la meme exigence
 * que pour un verdict d'efficacite ou une signature de rapport. Un lien anonyme
 * serait une accusation sans auteur.
 *
 * <p>Le declarant est l'identite de son COMPTE, jamais un nom recopie : un nom
 * recopie vieillit, et c'est l'annuaire qui sait l'afficher.
 *
 * <p>Le sens ne se renverse pas : {@code ncId} est l'ecart NOUVEAU,
 * {@code previousNcId} celui qu'il repete. C'est la cloture de l'action nee du
 * PRECEDENT que l'on interrogera.
 */
public record RecurrenceLink(UUID id, UUID ncId, UUID previousNcId,
                             UUID declaredBy, Instant declaredAt) {

    public RecurrenceLink {
        Objects.requireNonNull(ncId, "ncId");
        Objects.requireNonNull(previousNcId, "previousNcId");
        Objects.requireNonNull(declaredAt, "declaredAt");
        if (declaredBy == null) {
            throw new IllegalArgumentException(
                    "Un lien de recidive ne peut pas etre anonyme : il decide du sort d'une CAPA");
        }
        if (ncId.equals(previousNcId)) {
            throw new IllegalArgumentException("Un ecart n'est pas sa propre recidive");
        }
    }

    /** Un lien neuf, dont l'identite sera posee par la persistance. */
    public static RecurrenceLink declare(UUID ncId, UUID previousNcId,
                                         UUID declaredBy, Instant declaredAt) {
        return new RecurrenceLink(null, ncId, previousNcId, declaredBy, declaredAt);
    }
}
