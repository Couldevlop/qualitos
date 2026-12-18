package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import com.openlab.qualitos.quality.docs.DocumentStatus;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.VersionStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Les versions de la GED que la rédaction d'une procédure peut citer : la version
 * publiée en vigueur d'un document actif. Ce sont les seules que tout membre du
 * client peut lire (ADR 0081 : « les documents publiés restent lisibles par tous ») ;
 * un brouillon, une version en revue ou obsolète n'entre jamais au corpus.
 */
public interface PublishedGedVersionQuery extends Repository<DocumentVersion, UUID> {

    /** Les versions publiées en vigueur pas encore versées au corpus, les plus récentes d'abord. */
    @Query("select v from DocumentVersion v join fetch v.document d "
            + "where d.tenantId = :tenantId and d.status = :active and d.currentVersionId = v.id "
            + "and v.status = :published and not exists (select i.id from ProcedureRagIngestionJpaEntity i "
            + "where i.tenantId = :tenantId and i.documentVersionId = v.id) "
            + "order by v.publishedAt desc, v.id")
    List<DocumentVersion> findPublishedNotIngested(@Param("tenantId") UUID tenantId,
                                                   @Param("published") VersionStatus published,
                                                   @Param("active") DocumentStatus active,
                                                   Pageable page);

    /**
     * Code et titre des versions citées, si elles sont toujours la version publiée en
     * vigueur : un passage d'une version remplacée depuis n'est plus cité.
     */
    @Query("select v.id as versionId, d.code as code, d.title as title from DocumentVersion v join v.document d "
            + "where d.tenantId = :tenantId and v.id in :ids and d.status = :active "
            + "and d.currentVersionId = v.id and v.status = :published")
    List<PublishedVersionLabel> findPublishedLabels(@Param("tenantId") UUID tenantId,
                                                    @Param("ids") Collection<UUID> ids,
                                                    @Param("published") VersionStatus published,
                                                    @Param("active") DocumentStatus active);

    /** Projection : ce qui désigne une version citée. */
    interface PublishedVersionLabel {
        UUID getVersionId();

        String getCode();

        String getTitle();
    }
}
