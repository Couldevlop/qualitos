package com.openlab.qualitos.quality.supplier.ncrecurrence.infrastructure;

import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierNcRecurrenceLinkPort;
import jakarta.persistence.EntityManager;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Les liens de récidive, posés et relus en base. */
public class SupplierNcRecurrenceLinkAdapter implements SupplierNcRecurrenceLinkPort {

    private final SupplierNcRecurrenceLinkJpaRepository repository;
    private final EntityManager em;

    public SupplierNcRecurrenceLinkAdapter(SupplierNcRecurrenceLinkJpaRepository repository,
                                            EntityManager em) {
        this.repository = repository;
        this.em = em;
    }

    @Override
    public void link(UUID tenantId, UUID ncId, List<UUID> previousNcIds,
                     Instant declaredAt, UUID declaredById, String declaredByName) {
        for (UUID previous : previousNcIds) {
            SupplierNcRecurrenceLinkJpaEntity lien = new SupplierNcRecurrenceLinkJpaEntity();
            lien.setId(UUID.randomUUID());
            lien.setTenantId(tenantId);
            lien.setNcId(ncId);
            lien.setPreviousNcId(previous);
            lien.setDeclaredAt(declaredAt);
            lien.setDeclaredById(declaredById);
            lien.setDeclaredByName(declaredByName);
            repository.save(lien);
        }
    }

    @Override
    public List<UUID> previousOf(UUID tenantId, UUID ncId) {
        return repository.findByTenantIdAndNcIdOrderByDeclaredAtAsc(tenantId, ncId).stream()
                .map(SupplierNcRecurrenceLinkJpaEntity::getPreviousNcId)
                .toList();
    }

    @Override
    public List<UUID> recurrencesOf(UUID tenantId, UUID previousNcId) {
        return repository.findByTenantIdAndPreviousNcIdOrderByDeclaredAtAsc(tenantId, previousNcId)
                .stream()
                .map(SupplierNcRecurrenceLinkJpaEntity::getNcId)
                .toList();
    }

    /**
     * <p>Le FOURNISSEUR est dans la requête, et pas seulement le client : sans
     * lui, un lien vers l'écart d'un autre fournisseur passerait, et celui-ci
     * porterait une récidive qui n'est pas la sienne — donc une note dégradée
     * sans cause visible.
     */
    @Override
    public List<UUID> existing(UUID tenantId, UUID supplierId, List<UUID> ncIds) {
        if (ncIds == null || ncIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery(
                        """
                        select n.id from SupplierNonConformity n
                         where n.tenantId = :tenant
                           and n.supplierId = :supplier
                           and n.id in :ids
                        """, UUID.class)
                .setParameter("tenant", tenantId)
                .setParameter("supplier", supplierId)
                .setParameter("ids", ncIds)
                .getResultList();
    }
}
