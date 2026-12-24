package com.openlab.qualitos.quality.standards.evidenceupload.infrastructure;

import com.openlab.qualitos.quality.docs.DocumentDto;
import com.openlab.qualitos.quality.docs.DocumentFileService;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.docs.VersionStatus;
import com.openlab.qualitos.quality.standards.EvidenceType;
import com.openlab.qualitos.quality.standards.StandardsDto;
import com.openlab.qualitos.quality.standards.StandardsService;
import com.openlab.qualitos.quality.standards.evidenceupload.application.EvidenceUploadPorts;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Les adaptateurs du dépôt de preuve : ils passent par les services de la GED et du Standards Hub. */
class EvidenceUploadAdaptersTest {

    static final UUID OWNER = UUID.randomUUID();
    static final UUID DOCUMENT = UUID.randomUUID();

    static DocumentDto.VersionResponse version(UUID id, int number) {
        return new DocumentDto.VersionResponse(id, DOCUMENT, number, null, null, null, null, VersionStatus.DRAFT,
                OWNER, null, null, null, null, null, null, null, null, null, null, List.of());
    }

    static DocumentDto.DocumentResponse created(List<DocumentDto.VersionResponse> versions) {
        return new DocumentDto.DocumentResponse(DOCUMENT, UUID.randomUUID(), "PRV-20261220-091542-A1B2C3", "PV revue",
                GedEvidenceDepositAdapter.DESCRIPTION, DocumentType.RECORD, null, OWNER, null, false, null, null,
                versions, null, null, null, null, null);
    }

    @Test
    void la_ged_cree_un_enregistrement_puis_y_verse_le_fichier_sur_sa_derniere_version() {
        DocumentService documents = mock(DocumentService.class);
        DocumentFileService files = mock(DocumentFileService.class);
        UUID v1 = UUID.randomUUID();
        when(documents.createDocument(any())).thenReturn(created(List.of(version(UUID.randomUUID(), 0),
                version(v1, 1))));
        byte[] bytes = {1, 2};

        EvidenceUploadPorts.GedDeposit.Deposited d = new GedEvidenceDepositAdapter(documents, files).deposit(
                new EvidenceUploadPorts.GedDeposit.Request("PRV-20261220-091542-A1B2C3", "PV revue", "PV revue.pdf",
                        "application/pdf", bytes, OWNER));

        ArgumentCaptor<DocumentDto.CreateDocumentRequest> req =
                ArgumentCaptor.forClass(DocumentDto.CreateDocumentRequest.class);
        verify(documents).createDocument(req.capture());
        assertThat(req.getValue().code()).isEqualTo("PRV-20261220-091542-A1B2C3");
        assertThat(req.getValue().title()).isEqualTo("PV revue");
        assertThat(req.getValue().type()).isEqualTo(DocumentType.RECORD);
        assertThat(req.getValue().ownerId()).isEqualTo(OWNER);
        assertThat(req.getValue().description()).isEqualTo(GedEvidenceDepositAdapter.DESCRIPTION);
        assertThat(req.getValue().mandatoryRead()).isFalse();
        assertThat(req.getValue().initialContent()).isNull();
        verify(files).upload(DOCUMENT, v1, "application/pdf", "PV revue.pdf", bytes);
        assertThat(d).isEqualTo(new EvidenceUploadPorts.GedDeposit.Deposited(DOCUMENT, v1,
                "PRV-20261220-091542-A1B2C3"));
    }

    @Test
    void un_document_cree_sans_version_ne_recoit_pas_de_fichier() {
        DocumentService documents = mock(DocumentService.class);
        DocumentFileService files = mock(DocumentFileService.class);
        when(documents.createDocument(any())).thenReturn(created(List.of()));

        GedEvidenceDepositAdapter adapter = new GedEvidenceDepositAdapter(documents, files);
        EvidenceUploadPorts.GedDeposit.Request r = new EvidenceUploadPorts.GedDeposit.Request("C", "T", "f.pdf",
                null, new byte[]{1}, OWNER);
        assertThatThrownBy(() -> adapter.deposit(r)).isInstanceOf(IllegalStateException.class);
        verify(files, never()).upload(any(), any(), any(), any(), any());
    }

    @Test
    void la_preuve_est_posee_sous_son_type_par_le_service_du_standards_hub() {
        StandardsService standards = mock(StandardsService.class);
        UUID adoption = UUID.randomUUID();
        UUID requirement = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        Instant at = Instant.parse("2026-12-20T09:15:42Z");
        when(standards.linkEvidence(eq(adoption), any())).thenReturn(new StandardsDto.EvidenceResponse(evidence,
                adoption, requirement, "5.2.1", EvidenceType.DOCUMENT, DOCUMENT, null, "note", OWNER, at));

        EvidenceUploadPorts.EvidenceLink.Linked linked = new StandardsEvidenceLinkAdapter(standards)
                .linkDocument(adoption, requirement, EvidenceType.TRAINING_RECORD, DOCUMENT, "note", OWNER);

        ArgumentCaptor<StandardsDto.LinkEvidenceRequest> req =
                ArgumentCaptor.forClass(StandardsDto.LinkEvidenceRequest.class);
        verify(standards).linkEvidence(eq(adoption), req.capture());
        assertThat(req.getValue()).isEqualTo(new StandardsDto.LinkEvidenceRequest(requirement, EvidenceType.TRAINING_RECORD,
                DOCUMENT, null, "note", OWNER));
        assertThat(linked).isEqualTo(new EvidenceUploadPorts.EvidenceLink.Linked(evidence, requirement, "5.2.1", at));
    }
}
