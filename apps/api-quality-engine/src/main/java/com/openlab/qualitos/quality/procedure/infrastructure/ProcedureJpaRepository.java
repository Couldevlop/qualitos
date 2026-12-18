package com.openlab.qualitos.quality.procedure.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Les lignes {@code procedures}, toujours lues avec le client. */
public interface ProcedureJpaRepository extends JpaRepository<ProcedureJpaEntity, UUID> {

    Optional<ProcedureJpaEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    /** Les colonnes de résumé du client, sans le contenu en JSONB. */
    @Query("select p.id as id, p.code as code, p.titre as titre, p.version as version, p.status as status, "
            + "p.updatedAt as updatedAt from ProcedureJpaEntity p where p.tenantId = :tenantId "
            + "order by p.updatedAt desc")
    List<ListingRow> findListing(@Param("tenantId") UUID tenantId);

    /** Les colonnes de résumé de procédures désignées du client. */
    @Query("select p.id as id, p.code as code, p.titre as titre, p.version as version, p.status as status, "
            + "p.updatedAt as updatedAt from ProcedureJpaEntity p where p.tenantId = :tenantId and p.id in :ids "
            + "order by p.updatedAt desc")
    List<ListingRow> findListingByIds(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids);

    /**
     * Les procédures du client qu'un compte a créées ou dont il est signataire. Le
     * filtre sur les signataires se fait en base, par inclusion JSONB d'un motif lié
     * en paramètre ({@code [{"accountId":"…"}]}) : la liste ne relit pas le contenu.
     */
    @Query(value = "select p.id from procedures p where p.tenant_id = :tenantId "
            + "and (p.created_by = :accountId or p.signatories_json @> cast(:probe as jsonb))",
            nativeQuery = true)
    List<UUID> findIdsVisibleTo(@Param("tenantId") UUID tenantId, @Param("accountId") UUID accountId,
                                @Param("probe") String signatoryProbe);

    /** Les codes du client qui commencent par un préfixe (« PR-QUA- »). */
    @Query("select p.code from ProcedureJpaEntity p where p.tenantId = :tenantId and p.code like :prefix")
    List<String> findCodesLike(@Param("tenantId") UUID tenantId, @Param("prefix") String likePattern);

    /** Projection : une ligne de la liste. */
    interface ListingRow {
        UUID getId();

        String getCode();

        String getTitre();

        String getVersion();

        String getStatus();

        Instant getUpdatedAt();
    }
}
