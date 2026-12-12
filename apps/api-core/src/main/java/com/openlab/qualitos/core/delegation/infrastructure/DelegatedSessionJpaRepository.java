package com.openlab.qualitos.core.delegation.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface DelegatedSessionJpaRepository extends JpaRepository<DelegatedSessionJpaEntity, UUID> {

    /** Les 200 dernières sessions d'un client : l'écran n'a pas à en montrer davantage. */
    List<DelegatedSessionJpaEntity> findTop200ByTenantIdOrderByOpenedAtDesc(UUID tenantId);

    @Query("""
            select s from DelegatedSessionJpaEntity s
             where s.accountId = :accountId
               and s.endedAt is null
               and s.expiresAt > :now
             order by s.openedAt desc
            """)
    List<DelegatedSessionJpaEntity> findLiveByAccount(@Param("accountId") UUID accountId,
                                                       @Param("now") Instant now);
}
