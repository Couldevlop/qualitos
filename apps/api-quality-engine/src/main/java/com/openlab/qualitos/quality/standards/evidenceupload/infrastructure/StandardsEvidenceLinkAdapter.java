package com.openlab.qualitos.quality.standards.evidenceupload.infrastructure;

import com.openlab.qualitos.quality.standards.EvidenceType;
import com.openlab.qualitos.quality.standards.StandardsDto;
import com.openlab.qualitos.quality.standards.StandardsService;
import com.openlab.qualitos.quality.standards.evidenceupload.application.EvidenceUploadPorts;

import java.util.UUID;

/**
 * Pose la preuve par le service existant du Standards Hub : il vérifie que l'exigence
 * appartient à la norme adoptée, que l'adoption n'est pas retirée et que le document
 * n'est pas déjà lié à cette exigence. L'acteur vient du jeton, jamais du corps.
 */
public class StandardsEvidenceLinkAdapter implements EvidenceUploadPorts.EvidenceLink {

    private final StandardsService standards;

    public StandardsEvidenceLinkAdapter(StandardsService standards) {
        this.standards = standards;
    }

    @Override
    public Linked linkDocument(UUID adoptionId, UUID requirementId, EvidenceType type, UUID documentId, String note,
                               UUID actorId) {
        StandardsDto.EvidenceResponse ev = standards.linkEvidence(adoptionId, new StandardsDto.LinkEvidenceRequest(
                requirementId, type, documentId, null, note, actorId));
        return new Linked(ev.id(), ev.requirementId(), ev.requirementCode(), ev.linkedAt());
    }
}
