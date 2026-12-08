package com.openlab.qualitos.quality.dmaic;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DmaicProjectRepository extends JpaRepository<DmaicProject, UUID> {

    /**
     * Les projets d'un client portant exactement ce titre.
     *
     * <p>Une LISTE, et non un projet : rien n'impose l'unicité d'un titre. Le
     * lecteur décide ce qu'il fait d'une homonymie ; rendre « le premier »
     * aurait désigné un projet au hasard, sans que rien ne le signale.
     */
    java.util.List<DmaicProject> findByTenantIdAndTitle(UUID tenantId, String title);

    Page<DmaicProject> findByTenantId(UUID tenantId, Pageable pageable);

    Page<DmaicProject> findByTenantIdAndStatus(UUID tenantId, DmaicStatus status, Pageable pageable);

    Page<DmaicProject> findByTenantIdAndPhase(UUID tenantId, DmaicPhase phase, Pageable pageable);

    Optional<DmaicProject> findByIdAndTenantId(UUID id, UUID tenantId);
}
