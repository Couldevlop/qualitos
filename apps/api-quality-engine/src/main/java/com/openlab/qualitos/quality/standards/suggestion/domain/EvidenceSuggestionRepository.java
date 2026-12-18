package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance des suggestions, toujours lu dans le périmètre d'un client. */
public interface EvidenceSuggestionRepository {

    EvidenceSuggestion save(EvidenceSuggestion suggestion);

    Optional<EvidenceSuggestion> findById(UUID tenantId, UUID id);

    /** Toutes les suggestions du client, les plus récentes d'abord. */
    List<EvidenceSuggestion> findByTenant(UUID tenantId);

    /** Une suggestion existe-t-elle déjà pour cette preuve et cette clause cible ? */
    boolean existsFor(UUID tenantId, UUID sourceEvidenceId, ClauseKey target);
}
