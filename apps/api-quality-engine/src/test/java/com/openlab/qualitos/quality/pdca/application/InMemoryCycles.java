package com.openlab.qualitos.quality.pdca.application;

import com.openlab.qualitos.quality.pdca.domain.PdcaCycle;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleRepository;
import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import com.openlab.qualitos.quality.pdca.domain.PdcaStep;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Dépôt de cycles en mémoire : il pose les identifiants et borne les lectures au client. */
class InMemoryCycles implements PdcaCycleRepository {

    final Map<UUID, PdcaCycle> rows = new LinkedHashMap<>();
    CycleQuery lastQuery;

    @Override
    public PdcaCycle save(PdcaCycle cycle) {
        if (cycle.getId() == null) {
            cycle.assignId(UUID.randomUUID());
        }
        for (PdcaStep step : cycle.getSteps()) {
            if (step.getId() == null) {
                step.assignId(UUID.randomUUID());
            }
        }
        rows.put(cycle.getId(), cycle);
        return cycle;
    }

    @Override
    public Optional<PdcaCycle> findByIdAndTenantId(UUID id, UUID tenantId) {
        return Optional.ofNullable(rows.get(id)).filter(c -> c.getTenantId().equals(tenantId));
    }

    @Override
    public Optional<PdcaCycle> findForUpdate(UUID id, UUID tenantId) {
        return findByIdAndTenantId(id, tenantId);
    }

    @Override
    public boolean existsByIdAndTenantId(UUID id, UUID tenantId) {
        return findByIdAndTenantId(id, tenantId).isPresent();
    }

    @Override
    public CyclePage list(UUID tenantId, PdcaStatus status, CycleQuery query) {
        lastQuery = query;
        List<PdcaCycle> found = rows.values().stream()
                .filter(c -> c.getTenantId().equals(tenantId))
                .filter(c -> status == null || c.getStatus() == status)
                .toList();
        return new CyclePage(found, found.size());
    }
}
