package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.pdca.domain.PdcaCycle;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleRepository;
import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import com.openlab.qualitos.quality.pdca.domain.PdcaStep;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class PdcaCycleRepositoryAdapter implements PdcaCycleRepository {

    private final PdcaCycleJpaRepository cycles;
    private final PdcaStepJpaRepository steps;

    public PdcaCycleRepositoryAdapter(PdcaCycleJpaRepository cycles, PdcaStepJpaRepository steps) {
        this.cycles = cycles;
        this.steps = steps;
    }

    @Override
    public PdcaCycle save(PdcaCycle cycle) {
        PdcaCycleJpaEntity entity = cycle.getId() == null
                ? new PdcaCycleJpaEntity()
                : cycles.findByIdAndTenantId(cycle.getId(), cycle.getTenantId())
                        .orElseThrow(() -> new IllegalStateException(
                                "PDCA cycle vanished or belongs to another tenant: " + cycle.getId()));
        PdcaMapper.copy(cycle, entity);
        PdcaCycleJpaEntity saved = cycles.save(entity);
        cycle.assignId(saved.getId());
        saveSteps(cycle, saved);
        return cycle;
    }

    /** Seules les lignes changées sont réécrites : Hibernate compare chaque étape à ce qu'il a lu. */
    private void saveSteps(PdcaCycle cycle, PdcaCycleJpaEntity entity) {
        Set<UUID> kept = cycle.getSteps().stream()
                .map(PdcaStep::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        entity.getSteps().removeIf(s -> !kept.contains(s.getId()));
        Map<UUID, PdcaStepJpaEntity> known = entity.getSteps().stream()
                .collect(Collectors.toMap(PdcaStepJpaEntity::getId, Function.identity()));
        for (PdcaStep step : cycle.getSteps()) {
            if (step.getId() != null) {
                PdcaMapper.copy(step, known.get(step.getId()));
                continue;
            }
            PdcaStepJpaEntity added = new PdcaStepJpaEntity();
            added.setCycle(entity);
            PdcaMapper.copy(step, added);
            step.assignId(steps.save(added).getId());
            entity.getSteps().add(added);
        }
    }

    @Override
    public Optional<PdcaCycle> findByIdAndTenantId(UUID id, UUID tenantId) {
        return cycles.findByIdAndTenantId(id, tenantId).map(PdcaMapper::toDomain);
    }

    @Override
    public Optional<PdcaCycle> findForUpdate(UUID id, UUID tenantId) {
        return cycles.findForUpdate(id, tenantId).map(PdcaMapper::toDomain);
    }

    @Override
    public boolean existsByIdAndTenantId(UUID id, UUID tenantId) {
        return cycles.existsByIdAndTenantId(id, tenantId);
    }

    @Override
    public CyclePage list(UUID tenantId, PdcaStatus status, CycleQuery query) {
        Pageable pageable = PageRequest.of(query.page(), query.size(), Sort.by(query.sorts().stream()
                .map(PdcaCycleRepositoryAdapter::toOrder).toList()));
        Page<PdcaCycleJpaEntity> page = status != null
                ? cycles.findByTenantIdAndStatus(tenantId, status, pageable)
                : cycles.findByTenantId(tenantId, pageable);
        return new CyclePage(page.getContent().stream().map(PdcaMapper::toDomain).toList(),
                page.getTotalElements());
    }

    private static Sort.Order toOrder(CycleSort sort) {
        Sort.Order order = new Sort.Order(
                sort.ascending() ? Sort.Direction.ASC : Sort.Direction.DESC, sort.property());
        return sort.ignoreCase() ? order.ignoreCase() : order;
    }
}
