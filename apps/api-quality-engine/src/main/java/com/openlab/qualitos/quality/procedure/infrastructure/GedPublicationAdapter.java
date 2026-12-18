package com.openlab.qualitos.quality.procedure.infrastructure;

import com.openlab.qualitos.quality.docs.DocumentDto;
import com.openlab.qualitos.quality.docs.DocumentFileService;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.procedure.application.GedPublicationPort;

import java.util.Comparator;
import java.util.UUID;

/**
 * Verse une procédure approuvée dans la GED PAR SES SERVICES, jamais par ses tables :
 * les règles de la GED (code unique, processus du client, version en brouillon
 * unique, contrôle du fichier, quota) s'appliquent comme à tout dépôt.
 *
 * <p>Premier versement : un document de type PROCÉDURE rangé sous le processus
 * documentaire choisi, propriétaire le pilote, première version portant le texte du
 * document et son PDF. Versement d'une version suivante : une nouvelle version du
 * même document.
 *
 * <p>La version GED reste en BROUILLON. La GED n'admet une version approuvée qu'au
 * terme de son propre circuit (soumission avec fichier et signataires distincts de
 * l'auteur, signature de chacun, publication) ; aucune entrée ne permet de la
 * déclarer approuvée par des signatures recueillies ailleurs. Écrire le statut dans
 * ses tables contournerait ses invariants : ce point est laissé à l'arbitrage des
 * fondateurs (ADR 0166).
 */
public class GedPublicationAdapter implements GedPublicationPort {

    static final String PDF = "application/pdf";

    private final DocumentService documents;
    private final DocumentFileService files;

    public GedPublicationAdapter(DocumentService documents, DocumentFileService files) {
        this.documents = documents;
        this.files = files;
    }

    @Override
    public Published publish(PublishRequest r) {
        UUID documentId;
        UUID versionId;
        String code;
        if (r.existingDocumentId() == null) {
            DocumentDto.DocumentResponse created = documents.createDocument(new DocumentDto.CreateDocumentRequest(
                    r.code(), r.titre(), r.description(), DocumentType.PROCEDURE, r.ownerAccountId(), false,
                    r.textContent(), null, r.changeNote(), null, r.processId()));
            documentId = created.id();
            code = created.code();
            versionId = created.versions().stream()
                    .max(Comparator.comparing(DocumentDto.VersionResponse::versionNumber))
                    .orElseThrow(() -> new IllegalStateException("Document GED créé sans version"))
                    .id();
        } else {
            DocumentDto.VersionResponse version = documents.createVersion(r.existingDocumentId(),
                    new DocumentDto.CreateVersionRequest(r.textContent(), null, r.changeNote(), null));
            documentId = r.existingDocumentId();
            versionId = version.id();
            code = documents.findById(documentId).code();
        }
        files.upload(documentId, versionId, PDF, r.pdfFilename(), r.pdf());
        return new Published(documentId, code);
    }
}
