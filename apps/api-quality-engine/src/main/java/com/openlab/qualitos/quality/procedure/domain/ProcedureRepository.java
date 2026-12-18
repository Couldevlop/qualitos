package com.openlab.qualitos.quality.procedure.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance des procédures, toujours borné au client. */
public interface ProcedureRepository {

    Procedure save(Procedure procedure);

    Optional<Procedure> findById(UUID tenantId, UUID id);

    /** Les procédures du client, de la plus récemment modifiée à la plus ancienne. */
    List<Procedure> findAll(UUID tenantId);

    /**
     * Le prochain numéro libre pour un préfixe de code (« PR-QUA- ») : le plus grand
     * numéro déjà attribué chez ce client, plus un.
     */
    int nextSequence(UUID tenantId, String codePrefix);
}
