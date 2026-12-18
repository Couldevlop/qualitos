package com.openlab.qualitos.quality.procedure.infrastructure;

import com.openlab.qualitos.quality.docs.DocumentDto;
import com.openlab.qualitos.quality.docs.DocumentFileService;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalService;
import com.openlab.qualitos.quality.docs.sealed.domain.SealSource;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApproval;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedSignatory;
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
 * <p>L'approbation scellée et ancrée dans « Nouveau processus » est présentée à la
 * GED par son entrée dédiée (ADR 0168) : le sceau est vérifié AVANT tout dépôt —
 * un sceau invérifiable ne laisse ni document ni fichier — puis, version et fichier
 * déposés, la GED revérifie, conserve la preuve, approuve et publie la version.
 */
public class GedPublicationAdapter implements GedPublicationPort {

    static final String PDF = "application/pdf";

    private final DocumentService documents;
    private final DocumentFileService files;
    private final SealedApprovalService sealedApprovals;

    public GedPublicationAdapter(DocumentService documents, DocumentFileService files,
                                 SealedApprovalService sealedApprovals) {
        this.documents = documents;
        this.files = files;
        this.sealedApprovals = sealedApprovals;
    }

    @Override
    public Published publish(PublishRequest r) {
        SealedApproval approval = approval(r.seal());
        sealedApprovals.verify(approval);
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
        sealedApprovals.accept(documentId, versionId, approval);
        return new Published(documentId, code);
    }

    static SealedApproval approval(SealProof seal) {
        if (seal == null) {
            return null;
        }
        return new SealedApproval(SealSource.PROCEDURE, seal.procedureId(), seal.version(), seal.sealedHash(),
                seal.canonicalContent(), seal.signature(), seal.anchorTxRef(),
                seal.signatories() == null ? null : seal.signatories().stream()
                        .map(s -> new SealedSignatory(s.accountId(), s.displayName(), s.function(), s.signedAt(),
                                s.signedHash()))
                        .toList());
    }
}
