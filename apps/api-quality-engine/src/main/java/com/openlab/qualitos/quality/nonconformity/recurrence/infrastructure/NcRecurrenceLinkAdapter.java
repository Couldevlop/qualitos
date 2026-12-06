package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceLinkPort;
import jakarta.persistence.EntityManager;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Les liens de récidive, rangés dans {@code nc_recurrence_links}. */
public class NcRecurrenceLinkAdapter implements NcRecurrenceLinkPort {

    private final NcRecurrenceLinkJpaRepository repository;
    private final EntityManager em;

    public NcRecurrenceLinkAdapter(NcRecurrenceLinkJpaRepository repository, EntityManager em) {
        this.repository = repository;
        this.em = em;
    }

    @Override
    public void link(UUID tenantId, UUID ncId, List<UUID> previousNcIds,
                     Instant declaredAt, UUID declaredById, String declaredByName) {
        for (UUID previous : previousNcIds) {
            // Rejouer la même déclaration ne doit rien casser : la file
            // hors-ligne du mobile peut renvoyer une création déjà passée, et
            // l'index unique refuserait l'insertion sans rien expliquer.
            if (repository.existsByTenantIdAndNcIdAndPreviousNcId(tenantId, ncId, previous)) {
                continue;
            }
            repository.save(new NcRecurrenceLinkJpaEntity(UUID.randomUUID(), tenantId, ncId,
                    previous, declaredAt, declaredById, declaredByName));
        }
    }

    @Override
    public List<UUID> previousOf(UUID tenantId, UUID ncId) {
        return repository.findByTenantIdAndNcIdOrderByDeclaredAtAsc(tenantId, ncId).stream()
                .map(NcRecurrenceLinkJpaEntity::getPreviousNcId)
                .toList();
    }

    @Override
    public List<UUID> recurrencesOf(UUID tenantId, UUID previousNcId) {
        return repository.findByTenantIdAndPreviousNcIdOrderByDeclaredAtAsc(tenantId, previousNcId).stream()
                .map(NcRecurrenceLinkJpaEntity::getNcId)
                .toList();
    }

    @Override
    public List<UUID> existing(UUID tenantId, List<UUID> ncIds) {
        if (ncIds == null || ncIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery(
                        "select n.id from NonConformity n where n.tenantId = :tenant and n.id in :ids",
                        UUID.class)
                .setParameter("tenant", tenantId)
                .setParameter("ids", ncIds)
                .getResultList();
    }
}
