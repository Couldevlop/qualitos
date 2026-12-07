package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;

import java.util.Optional;
import java.util.UUID;

/**
 * Port sortant — de quoi relire un écart sans quitter la fenêtre de saisie.
 *
 * <p>Ce que le lecteur doit voir pour trancher « est-ce le même problème ? » :
 * le titre, la cause racine trouvée, et les actions qui en sont nées. Rien de
 * plus : cette fenêtre se lit, elle ne se modifie pas.
 */
public interface NcSummaryPort {

    /**
     * <p>Un écart hors de la portée du lecteur est rendu VIDE, et non refusé :
     * un refus distinguerait « existe mais pas pour vous » de « n'existe pas »,
     * et dirait donc ce que la restriction cache.
     */
    Optional<NcRecurrenceDto.Summary> summary(UUID tenantId, UUID ncId, ReaderScope scope);
}
