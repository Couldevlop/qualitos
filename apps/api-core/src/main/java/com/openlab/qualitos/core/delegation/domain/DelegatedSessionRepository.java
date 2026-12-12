package com.openlab.qualitos.core.delegation.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance des sessions déléguées, réalisé en infrastructure. */
public interface DelegatedSessionRepository {

    DelegatedSession save(DelegatedSession session);

    Optional<DelegatedSession> findById(UUID id);

    /** Les sessions ouvertes chez ce client, les plus récentes d'abord. */
    List<DelegatedSession> findByTenant(UUID tenantId);

    /** Les sessions de ce compte encore ouvertes à cet instant. */
    List<DelegatedSession> findLiveByAccount(UUID accountId, Instant now);
}
