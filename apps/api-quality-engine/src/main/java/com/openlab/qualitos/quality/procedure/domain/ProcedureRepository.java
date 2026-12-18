package com.openlab.qualitos.quality.procedure.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance des procédures, toujours borné au client. */
public interface ProcedureRepository {

    Procedure save(Procedure procedure);

    Optional<Procedure> findById(UUID tenantId, UUID id);

    /** Le résumé des procédures du client, de la plus récemment modifiée à la plus ancienne. */
    List<ProcedureListing> findListing(UUID tenantId);

    /**
     * Le résumé des seules procédures qu'un compte a créées ou qu'il doit signer, dans
     * le même ordre.
     */
    List<ProcedureListing> findListingVisibleTo(UUID tenantId, UUID accountId);

    /**
     * Le prochain numéro libre pour un préfixe de code (« PR-QUA- ») : le plus grand
     * numéro déjà attribué chez ce client, plus un.
     */
    int nextSequence(UUID tenantId, String codePrefix);
}
