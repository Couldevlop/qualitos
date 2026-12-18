package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.docs.Document;
import com.openlab.qualitos.quality.docs.DocumentBlob;
import com.openlab.qualitos.quality.docs.DocumentRepository;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.DocumentVersionRepository;
import com.openlab.qualitos.quality.docs.SignatoryDecision;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentRef;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.GZIPInputStream;

/**
 * Le texte de la version d'un document de la GED qui fait foi.
 *
 * <p>La version lue est la version en vigueur du document (la dernière publiée) ;
 * un document jamais publié est lu dans sa dernière version, dont le statut
 * s'affiche sur la suggestion pour que la personne qui décide le voie.
 *
 * <p>Le fichier de la version est relu tel que la GED l'a stocké — décompressé
 * s'il l'a été (ADR 0094). Sans fichier, le texte saisi dans la version fait foi.
 */
@Component
public class GedDocumentContentReader implements SuggestionPorts.DocumentContentReader {

    /** Au-delà, l'IA ne lirait rien de plus (borne des invites, ADR 0017). */
    static final int EXTRACTION_CAP_CHARS = 25_000;

    /**
     * Plafond de lecture d'un fichier : au-dessus de la taille maximale admise par la GED.
     * Un fichier qui le dépasse une fois décompressé n'est pas lu du tout — tronqué, il
     * ne serait plus un fichier valide, et la décompression ne doit pas pouvoir grossir
     * sans borne en mémoire.
     */
    static final int MAX_FILE_BYTES = 64 * 1024 * 1024;

    private final DocumentRepository documents;
    private final DocumentVersionRepository versions;
    private final ObjectProvider<ObjectStorage> storage;
    private final SuggestionPorts.TenantProvider tenants;

    public GedDocumentContentReader(DocumentRepository documents, DocumentVersionRepository versions,
                                    ObjectProvider<ObjectStorage> storage, SuggestionPorts.TenantProvider tenants) {
        this.documents = documents;
        this.versions = versions;
        this.storage = storage;
        this.tenants = tenants;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DocumentContent> read(UUID documentId) {
        Optional<Document> found = documents.findByIdAndTenantId(documentId, tenants.requireTenantId());
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Document document = found.get();
        Optional<DocumentVersion> version = versionOf(document);
        if (version.isEmpty()) {
            return Optional.empty();
        }
        DocumentVersion v = version.get();
        return text(v)
                .filter(t -> t.pages().stream().anyMatch(p -> p != null && !p.isBlank()))
                .map(t -> new DocumentContent(new DocumentRef(document.getId(), document.getTitle(), v.getId(),
                        v.getVersionNumber(), v.getStatus() == null ? null : v.getStatus().name(), signed(v),
                        v.getContentHash()), t.pages(), t.paginated()));
    }

    private Optional<DocumentVersion> versionOf(Document document) {
        if (document.getCurrentVersionId() != null) {
            Optional<DocumentVersion> current = versions.findByIdAndDocumentId(document.getCurrentVersionId(),
                    document.getId());
            if (current.isPresent()) {
                return current;
            }
        }
        return document.getVersions().stream().max(Comparator.comparing(DocumentVersion::getVersionNumber));
    }

    private Optional<DocumentTextExtractor.Extracted> text(DocumentVersion v) {
        DocumentBlob blob = v.getBlob();
        if (blob != null) {
            return bytes(blob).flatMap(b -> DocumentTextExtractor.extract(blob.getContentType(), b,
                    EXTRACTION_CAP_CHARS));
        }
        String inline = v.getContent();
        if (inline == null || inline.isBlank()) {
            return Optional.empty();
        }
        String clipped = inline.length() <= EXTRACTION_CAP_CHARS ? inline : inline.substring(0, EXTRACTION_CAP_CHARS);
        return Optional.of(new DocumentTextExtractor.Extracted(List.of(clipped), false));
    }

    private Optional<byte[]> bytes(DocumentBlob blob) {
        ObjectStorage store = storage.getIfAvailable();
        if (store == null) {
            return Optional.empty();
        }
        try (ObjectStorage.StoredContent content = store.open(blob.getObjectKey());
             InputStream in = "gzip".equalsIgnoreCase(content.contentEncoding())
                     ? new GZIPInputStream(content.body()) : content.body()) {
            byte[] read = in.readNBytes(MAX_FILE_BYTES + 1);
            return read.length > MAX_FILE_BYTES ? Optional.empty() : Optional.of(read);
        } catch (IOException | RuntimeException unreadable) {
            // Stockage absent, objet retiré ou illisible : ce fichier ne fonde rien.
            return Optional.empty();
        }
    }

    /** Signée : la version a des signataires désignés, et tous ont signé (ADR 0099). */
    static boolean signed(DocumentVersion v) {
        return !v.getSignatories().isEmpty()
                && v.getSignatories().stream().allMatch(s -> s.getDecision() == SignatoryDecision.APPROVED);
    }
}
