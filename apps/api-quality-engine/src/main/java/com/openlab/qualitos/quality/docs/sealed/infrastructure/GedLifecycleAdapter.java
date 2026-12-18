package com.openlab.qualitos.quality.docs.sealed.infrastructure;

import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.DocumentVersionNotFoundException;
import com.openlab.qualitos.quality.docs.DocumentVersionRepository;
import com.openlab.qualitos.quality.docs.VersionStatus;
import com.openlab.qualitos.quality.docs.sealed.application.GedLifecyclePort;

import java.time.Instant;
import java.util.UUID;

/**
 * Passe la version approuvée — la décision a été prise par le domaine, sceau
 * vérifié — puis la publie par la publication ORDINAIRE de la GED
 * ({@link DocumentService#publishVersion}) : version précédente obsolète, version
 * courante, document en vigueur, prochaine revue. Aucun de ces effets n'est
 * recopié ici.
 */
public class GedLifecycleAdapter implements GedLifecyclePort {

    private final DocumentVersionRepository versions;
    private final DocumentService documents;

    public GedLifecycleAdapter(DocumentVersionRepository versions, DocumentService documents) {
        this.versions = versions;
        this.documents = documents;
    }

    @Override
    public void approveAndPublish(UUID documentId, UUID versionId, UUID approvedBy, Instant approvedAt) {
        DocumentVersion v = versions.findByIdAndDocumentId(versionId, documentId)
                .orElseThrow(() -> new DocumentVersionNotFoundException(versionId));
        v.setStatus(VersionStatus.APPROVED);
        v.setApprovedBy(approvedBy);
        v.setApprovedAt(approvedAt);
        versions.save(v);
        documents.publishVersion(documentId, versionId);
    }
}
