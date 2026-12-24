package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.standards.suggestion.domain.Assessment;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentRef;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestion;
import com.openlab.qualitos.quality.standards.suggestion.domain.RefusalReason;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionOrigin;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStatus;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionTarget;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionVerdict;

import java.util.List;

/** Agrégat ⇄ ligne. « Ce qui manque » se range en liste JSON. */
final class EvidenceSuggestionMapper {

    private static final TypeReference<List<String>> STRINGS = new TypeReference<>() { };

    private EvidenceSuggestionMapper() {
    }

    static EvidenceSuggestionJpaEntity toEntity(EvidenceSuggestion s, EvidenceSuggestionJpaEntity target,
                                                ObjectMapper json) {
        EvidenceSuggestionJpaEntity e = target != null ? target : new EvidenceSuggestionJpaEntity();
        SuggestionOrigin origin = s.getOrigin();
        DocumentRef doc = origin.document();
        e.setId(s.getId());
        e.setTenantId(s.getTenantId());
        e.setSourceEvidenceId(origin.evidenceId());
        e.setSourceAdoptionId(origin.adoptionId());
        e.setSourceStandardCode(origin.clause().standardCode());
        e.setSourceClauseCode(origin.clause().clauseCode());
        e.setDocumentId(doc.documentId());
        e.setDocumentTitle(doc.title());
        e.setDocumentVersionId(doc.versionId());
        e.setDocumentVersionNumber(doc.versionNumber());
        e.setDocumentVersionStatus(doc.versionStatus());
        e.setDocumentSigned(doc.signed());
        e.setDocumentContentHash(doc.contentHash());
        e.setTargetAdoptionId(s.getTarget().adoptionId());
        e.setTargetStandardCode(s.getTarget().clause().standardCode());
        e.setTargetClauseCode(s.getTarget().clause().clauseCode());
        e.setLinkType(s.getTarget().linkType().name());
        e.setLinkConfidence(s.getTarget().linkConfidence());
        Assessment a = s.getAssessment();
        if (a != null) {
            e.setVerdict(a.verdict().name());
            e.setConfidence(a.confidence());
            e.setJustification(a.justification());
            e.setPassage(a.passage());
            e.setPassagePage(a.passagePage());
            e.setMissingJson(write(a.missing(), json));
            e.setTextTruncated(a.textTruncated());
        }
        e.setStatus(s.getStatus().name());
        e.setRefusalReason(s.getRefusalReason() == null ? null : s.getRefusalReason().name());
        e.setDecidedBy(s.getDecidedBy());
        e.setDecidedAt(s.getDecidedAt());
        e.setCreatedAt(s.getCreatedAt());
        return e;
    }

    static EvidenceSuggestion toDomain(EvidenceSuggestionJpaEntity e, ObjectMapper json) {
        SuggestionOrigin origin = new SuggestionOrigin(e.getSourceEvidenceId(), e.getSourceAdoptionId(),
                new ClauseKey(e.getSourceStandardCode(), e.getSourceClauseCode()),
                new DocumentRef(e.getDocumentId(), e.getDocumentTitle(), e.getDocumentVersionId(),
                        e.getDocumentVersionNumber(), e.getDocumentVersionStatus(), e.isDocumentSigned(),
                        e.getDocumentContentHash()));
        SuggestionTarget target = new SuggestionTarget(e.getTargetAdoptionId(),
                new ClauseKey(e.getTargetStandardCode(), e.getTargetClauseCode()),
                CatalogueLinkType.valueOf(e.getLinkType()), e.getLinkConfidence());
        Assessment assessment = e.getVerdict() == null ? null
                : new Assessment(SuggestionVerdict.valueOf(e.getVerdict()), e.getConfidence(),
                        e.getJustification(), e.getPassage(), e.getPassagePage(),
                        read(e.getMissingJson(), json), e.isTextTruncated());
        return EvidenceSuggestion.rehydrate(e.getId(), e.getTenantId(), origin, target, assessment,
                SuggestionStatus.valueOf(e.getStatus()), e.getCreatedAt(), e.getDecidedBy(), e.getDecidedAt(),
                e.getRefusalReason() == null ? null : RefusalReason.valueOf(e.getRefusalReason()));
    }

    static String write(List<String> values, ObjectMapper json) {
        try {
            return json.writeValueAsString(values);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Liste « ce qui manque » impossible à sérialiser", ex);
        }
    }

    static List<String> read(String value, ObjectMapper json) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        try {
            return json.readValue(value, STRINGS);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Liste « ce qui manque » illisible", ex);
        }
    }
}
