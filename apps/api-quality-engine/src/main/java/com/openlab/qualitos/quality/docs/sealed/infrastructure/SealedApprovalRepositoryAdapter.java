package com.openlab.qualitos.quality.docs.sealed.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.docs.Document;
import com.openlab.qualitos.quality.docs.DocumentRepository;
import com.openlab.qualitos.quality.docs.DocumentStatus;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.docs.DocumentVersionRepository;
import com.openlab.qualitos.quality.docs.VersionStatus;
import com.openlab.qualitos.quality.docs.sealed.domain.SealSource;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApproval;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRecord;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRepository;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedGedVersion;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedSignatory;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Lit les versions par les dépôts de la GED (document du client d'abord : une
 * version d'un autre client n'est jamais trouvée) et conserve les preuves dans
 * {@code document_version_seals}. Les signataires y sont en JSONB, sous une forme
 * propre à la persistance.
 */
public class SealedApprovalRepositoryAdapter implements SealedApprovalRepository {

    private static final TypeReference<List<SignatoryRow>> ROWS = new TypeReference<>() {
    };

    private final DocumentRepository documents;
    private final DocumentVersionRepository versions;
    private final SealedApprovalJpaRepository seals;
    private final ObjectMapper json;

    public SealedApprovalRepositoryAdapter(DocumentRepository documents, DocumentVersionRepository versions,
                                           SealedApprovalJpaRepository seals, ObjectMapper json) {
        this.documents = documents;
        this.versions = versions;
        this.seals = seals;
        this.json = json;
    }

    @Override
    public Optional<SealedGedVersion> findVersion(UUID tenantId, UUID documentId, UUID versionId) {
        Optional<Document> document = documents.findByIdAndTenantId(documentId, tenantId);
        if (document.isEmpty()) {
            return Optional.empty();
        }
        Document d = document.get();
        return versions.findByIdAndDocumentId(versionId, documentId).map(v -> new SealedGedVersion(tenantId,
                documentId, versionId, v.getVersionNumber(), d.getType() == DocumentType.PROCEDURE,
                d.getStatus() == DocumentStatus.ARCHIVED, v.getStatus() == VersionStatus.DRAFT,
                v.getBlob() != null, seals.existsByTenantIdAndDocumentVersionId(tenantId, versionId)));
    }

    @Override
    public boolean documentExists(UUID tenantId, UUID documentId) {
        return documents.findByIdAndTenantId(documentId, tenantId).isPresent();
    }

    @Override
    public void save(SealedApprovalRecord r) {
        SealedApproval a = r.approval();
        SealedApprovalJpaEntity e = new SealedApprovalJpaEntity();
        e.setId(r.id());
        e.setTenantId(r.tenantId());
        e.setDocumentId(r.documentId());
        e.setDocumentVersionId(r.versionId());
        e.setVersionNumber(r.versionNumber());
        e.setSource(a.source().name());
        e.setSourceId(a.sourceId());
        e.setSourceVersion(a.sourceVersion());
        e.setSealedHash(a.sealedHash());
        e.setSealedContent(a.sealedContent());
        e.setSealSignature(a.sealSignature());
        e.setAnchorTxRef(a.anchorTxRef());
        e.setSignatoriesJson(write(a.signatories().stream()
                .map(s -> new SignatoryRow(s.accountId(), s.displayName(), s.function(), s.signedAt(),
                        s.signedHash()))
                .toList()));
        e.setAcceptedBy(r.acceptedBy());
        e.setAcceptedAt(r.acceptedAt());
        seals.saveAndFlush(e);
    }

    @Override
    public List<SealedApprovalRecord> findByDocument(UUID tenantId, UUID documentId) {
        return seals.findByTenantIdAndDocumentIdOrderByVersionNumberDesc(tenantId, documentId).stream()
                .map(this::toRecord).toList();
    }

    private SealedApprovalRecord toRecord(SealedApprovalJpaEntity e) {
        List<SealedSignatory> signatories = read(e.getSignatoriesJson()).stream()
                .map(s -> new SealedSignatory(s.accountId(), s.displayName(), s.function(), s.signedAt(),
                        s.signedHash()))
                .toList();
        SealedApproval approval = new SealedApproval(SealSource.valueOf(e.getSource()), e.getSourceId(),
                e.getSourceVersion(), e.getSealedHash(), e.getSealedContent(), e.getSealSignature(),
                e.getAnchorTxRef(), signatories);
        return new SealedApprovalRecord(e.getId(), e.getTenantId(), e.getDocumentId(), e.getDocumentVersionId(),
                e.getVersionNumber(), approval, e.getAcceptedBy(), e.getAcceptedAt());
    }

    private String write(List<SignatoryRow> rows) {
        try {
            return json.writeValueAsString(rows);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Signataires du sceau illisibles", e);
        }
    }

    private List<SignatoryRow> read(String value) {
        try {
            return json.readValue(value, ROWS);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Signataires du sceau illisibles", e);
        }
    }

    /** La forme persistée d'un signataire : renommer un champ du domaine ne la change pas. */
    record SignatoryRow(UUID accountId, String displayName, String function, Instant signedAt,
                        String signedHash) {
    }
}
