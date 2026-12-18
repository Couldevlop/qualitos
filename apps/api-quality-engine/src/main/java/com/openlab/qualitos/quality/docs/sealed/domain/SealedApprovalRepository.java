package com.openlab.qualitos.quality.docs.sealed.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Les versions de la GED et les preuves d'approbation scellée, par client. */
public interface SealedApprovalRepository {

    /** La version, si le document appartient au client ; vide sinon. */
    Optional<SealedGedVersion> findVersion(UUID tenantId, UUID documentId, UUID versionId);

    boolean documentExists(UUID tenantId, UUID documentId);

    void save(SealedApprovalRecord record);

    /** Les preuves du document, de la version la plus récente à la plus ancienne. */
    List<SealedApprovalRecord> findByDocument(UUID tenantId, UUID documentId);
}
