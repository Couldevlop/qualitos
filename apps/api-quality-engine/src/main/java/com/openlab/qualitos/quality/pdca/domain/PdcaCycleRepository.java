package com.openlab.qualitos.quality.pdca.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance des cycles. Toute lecture est bornée au client. */
public interface PdcaCycleRepository {

    /** Enregistre le cycle et ses étapes ; pose les identifiants de ce qui est neuf. */
    PdcaCycle save(PdcaCycle cycle);

    Optional<PdcaCycle> findByIdAndTenantId(UUID id, UUID tenantId);

    /**
     * Le cycle à modifier, retenu jusqu'à la fin de la transaction : deux
     * écritures simultanées passent l'une après l'autre, et la seconde juge
     * l'état laissé par la première.
     */
    Optional<PdcaCycle> findForUpdate(UUID id, UUID tenantId);

    boolean existsByIdAndTenantId(UUID id, UUID tenantId);

    /** Les cycles du client ; {@code status} nul = tous. */
    CyclePage list(UUID tenantId, PdcaStatus status, CycleQuery query);

    record CycleQuery(int page, int size, List<CycleSort> sorts) {}

    record CycleSort(String property, boolean ascending, boolean ignoreCase) {}

    record CyclePage(List<PdcaCycle> content, long totalElements) {}
}
