package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Port sortant — les liens de récidive déclarés.
 *
 * <p>Déclaré par la couche qui s'en sert, réalisé dans {@code infrastructure}
 * (§18.3 #3).
 */
public interface NcRecurrenceLinkPort {

    /** Pose les liens d'un écart vers les écarts antérieurs reconnus. */
    void link(UUID tenantId, UUID ncId, List<UUID> previousNcIds,
              Instant declaredAt, UUID declaredById, String declaredByName);

    /** De quels écarts antérieurs cet écart a été déclaré la reprise. */
    List<UUID> previousOf(UUID tenantId, UUID ncId);

    /** Les écarts qui ont été déclarés des reprises de celui-ci. */
    List<UUID> recurrencesOf(UUID tenantId, UUID previousNcId);

    /**
     * Les écarts du client qui existent vraiment, parmi ceux-ci.
     *
     * <p>Les identifiants viennent d'une requête : poser un lien vers un écart
     * d'un autre client, ou vers rien du tout, salirait la mesure d'efficacité
     * sans qu'aucun écran ne le montre jamais.
     *
     * <p>La portée du lecteur compte ici aussi : un écart qu'il n'a pas le droit
     * de voir doit lui être INTROUVABLE, pas « refusé » — sinon le refus même
     * lui apprend que cet écart existe.
     */
    List<UUID> existing(UUID tenantId, List<UUID> ncIds, ReaderScope scope);
}
