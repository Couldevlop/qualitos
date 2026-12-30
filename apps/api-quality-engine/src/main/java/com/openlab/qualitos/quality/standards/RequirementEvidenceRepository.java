package com.openlab.qualitos.quality.standards;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RequirementEvidenceRepository extends JpaRepository<RequirementEvidence, UUID> {

    Optional<RequirementEvidence> findByIdAndTenantStandardId(UUID id, UUID tenantStandardId);

    List<RequirementEvidence> findByTenantStandardId(UUID tenantStandardId);

    boolean existsByTenantStandardIdAndRequirementIdAndEvidenceRefId(
            UUID tenantStandardId, UUID requirementId, UUID evidenceRefId);

    /**
     * Le fichier de ce document est déjà lié à l'exigence, sous un autre document de la GED :
     * chaque dépôt crée un document, mais un même contenu n'a qu'un seul fichier (ADR 0094).
     * Seule la dernière version de chaque document compte.
     */
    @Query("""
            select count(e) > 0 from RequirementEvidence e, DocumentVersion linked, DocumentVersion offered
            where e.tenantStandard.id = :adoptionId and e.requirement.id = :requirementId
              and linked.document.id = e.evidenceRefId and offered.document.id = :documentId
              and linked.document.id <> offered.document.id
              and linked.blob = offered.blob
              and linked.versionNumber = (select max(v.versionNumber) from DocumentVersion v
                                          where v.document = linked.document)
              and offered.versionNumber = (select max(w.versionNumber) from DocumentVersion w
                                           where w.document = offered.document)
            """)
    boolean sameFileLinked(@Param("adoptionId") UUID adoptionId, @Param("requirementId") UUID requirementId,
                           @Param("documentId") UUID documentId);
}
