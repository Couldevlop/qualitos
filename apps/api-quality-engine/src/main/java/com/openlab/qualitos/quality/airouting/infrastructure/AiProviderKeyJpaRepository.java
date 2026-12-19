package com.openlab.qualitos.quality.airouting.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Chaque requête fixe sa portée en dur : la plateforme ne se lit qu'avec
 * {@code scope = 'PLATFORM'}, un client qu'avec {@code scope = 'TENANT'} ET son
 * identifiant. Aucune ne prend la portée en paramètre.
 */
public interface AiProviderKeyJpaRepository extends JpaRepository<AiProviderKeyJpaEntity, UUID> {

    @Query("select k from AiProviderKeyJpaEntity k where k.scope = 'PLATFORM' and k.provider = :provider")
    Optional<AiProviderKeyJpaEntity> findPlatform(@Param("provider") String provider);

    @Query("select k from AiProviderKeyJpaEntity k "
            + "where k.scope = 'TENANT' and k.tenantId = :tenantId and k.provider = :provider")
    Optional<AiProviderKeyJpaEntity> findForTenant(@Param("tenantId") UUID tenantId,
                                                   @Param("provider") String provider);

    @Query("select k from AiProviderKeyJpaEntity k where k.scope = 'PLATFORM' order by k.provider")
    List<AiProviderKeyJpaEntity> listPlatform();

    @Query("select k from AiProviderKeyJpaEntity k "
            + "where k.scope = 'TENANT' and k.tenantId = :tenantId order by k.provider")
    List<AiProviderKeyJpaEntity> listForTenant(@Param("tenantId") UUID tenantId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from AiProviderKeyJpaEntity k where k.scope = 'PLATFORM' and k.provider = :provider")
    int deletePlatform(@Param("provider") String provider);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from AiProviderKeyJpaEntity k "
            + "where k.scope = 'TENANT' and k.tenantId = :tenantId and k.provider = :provider")
    int deleteForTenant(@Param("tenantId") UUID tenantId, @Param("provider") String provider);
}
