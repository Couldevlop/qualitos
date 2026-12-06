package com.openlab.qualitos.quality.nonconformity.recurrence.application;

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

    Optional<NcRecurrenceDto.Summary> summary(UUID tenantId, UUID ncId);
}
