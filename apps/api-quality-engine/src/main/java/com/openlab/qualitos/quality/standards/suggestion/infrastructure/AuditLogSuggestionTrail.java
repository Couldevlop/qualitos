package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentRef;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestion;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Inscrit chaque décision au journal chaîné du client : qui (l'acteur du
 * jeton), quand, le motif ou le verdict accepté, et la version du document que
 * l'IA a lue. Aucune donnée personnelle : des identifiants et des codes.
 */
@Component
public class AuditLogSuggestionTrail implements SuggestionPorts.AuditTrail {

    static final String RESOURCE_TYPE = "standard-evidence-suggestion";

    private final AuditEventService auditEvents;
    private final ObjectMapper json;

    public AuditLogSuggestionTrail(AuditEventService auditEvents, ObjectMapper json) {
        this.auditEvents = auditEvents;
        this.json = json;
    }

    @Override
    public void recordDecision(EvidenceSuggestion s, int evidenceCreated) {
        String action = switch (s.getStatus()) {
            case ACCEPTED -> "accepted";
            case ACCEPTED_PARTIAL -> "accepted-partial";
            case REFUSED -> "refused";
            default -> throw new IllegalArgumentException("Pas une décision : " + s.getStatus());
        };
        DocumentRef doc = s.getOrigin().document();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sourceEvidenceId", s.getOrigin().evidenceId());
        payload.put("source", s.getOrigin().clause().standardCode() + " " + s.getOrigin().clause().clauseCode());
        payload.put("target", s.getTarget().clause().standardCode() + " " + s.getTarget().clause().clauseCode());
        payload.put("targetAdoptionId", s.getTarget().adoptionId());
        payload.put("linkType", s.getTarget().linkType().name());
        payload.put("linkConfidence", s.getTarget().linkConfidence());
        payload.put("verdict", s.getAssessment().verdict().name());
        payload.put("confidence", s.getAssessment().confidence());
        payload.put("refusalReason", s.getRefusalReason() == null ? null : s.getRefusalReason().name());
        payload.put("documentId", doc.documentId());
        payload.put("documentVersionId", doc.versionId());
        payload.put("documentVersionNumber", doc.versionNumber());
        payload.put("documentVersionStatus", doc.versionStatus());
        payload.put("documentContentHash", doc.contentHash());
        payload.put("evidenceCreated", evidenceCreated);
        String summary = "Suggestion de preuve " + action + " : " + payload.get("source") + " → " + payload.get("target")
                + " (v" + doc.versionNumber() + ")";
        auditEvents.recordForTenant(s.getTenantId(), new AuditEventDto.RecordEventRequest(
                s.getDecidedAt(), ActorType.USER, s.getDecidedBy(),
                "standards.evidence-suggestion." + action, RESOURCE_TYPE, s.getId(),
                summary, write(payload), null, null));
    }

    private String write(Map<String, Object> payload) {
        try {
            return json.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Détail d'audit impossible à sérialiser", ex);
        }
    }
}
