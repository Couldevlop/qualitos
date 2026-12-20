package com.openlab.qualitos.quality.standards.evidenceupload.infrastructure;

import com.openlab.qualitos.quality.docs.DocumentDto;
import com.openlab.qualitos.quality.docs.DocumentFileService;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.standards.evidenceupload.application.EvidenceUploadPorts;

import java.util.Comparator;

/**
 * Verse le fichier d'une preuve dans la GED PAR SES SERVICES, jamais par ses tables,
 * sur le modèle du versement d'une procédure (GedPublicationAdapter) : code unique,
 * version en brouillon, contrôle du type et de la signature binaire, taille et quota
 * du client, déduplication par empreinte SHA-256 s'appliquent comme à tout dépôt.
 *
 * <p>Le document est un ENREGISTREMENT (RECORD) : une preuve est de l'information
 * documentée conservée, pas une procédure qu'on tient à jour. Son propriétaire est la
 * personne qui l'a déposée.
 */
public class GedEvidenceDepositAdapter implements EvidenceUploadPorts.GedDeposit {

    static final String DESCRIPTION = "Preuve déposée depuis le Standards Hub.";
    static final String CHANGE_NOTE = "Dépôt d'une preuve depuis le Standards Hub";

    private final DocumentService documents;
    private final DocumentFileService files;

    public GedEvidenceDepositAdapter(DocumentService documents, DocumentFileService files) {
        this.documents = documents;
        this.files = files;
    }

    @Override
    public Deposited deposit(Request r) {
        DocumentDto.DocumentResponse created = documents.createDocument(new DocumentDto.CreateDocumentRequest(
                r.code(), r.title(), DESCRIPTION, DocumentType.RECORD, r.ownerId(), false,
                null, null, CHANGE_NOTE, null, null));
        DocumentDto.VersionResponse version = created.versions().stream()
                .max(Comparator.comparing(DocumentDto.VersionResponse::versionNumber))
                .orElseThrow(() -> new IllegalStateException("Document GED créé sans version"));
        files.upload(created.id(), version.id(), r.contentType(), r.fileName(), r.content());
        return new Deposited(created.id(), version.id(), created.code());
    }
}
