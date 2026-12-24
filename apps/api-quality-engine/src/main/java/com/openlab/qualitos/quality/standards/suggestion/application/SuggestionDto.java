package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisFailure;
import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisOutcome;
import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisStatus;
import com.openlab.qualitos.quality.standards.suggestion.domain.Assessment;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceAnalysis;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestion;
import com.openlab.qualitos.quality.standards.suggestion.domain.RefusalReason;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStatus;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionVerdict;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Ce que le cas d'usage rend : ses propres types, aucun type de cadre. */
public final class SuggestionDto {

    private SuggestionDto() {
    }

    public record AnalysisResult(AnalysisOutcome outcome, int proposed, int tooWeak) {
    }

    /** Une analyse menée en arrière-plan : son état, puis son résultat ou sa raison d'échec. */
    public record AnalysisView(
            UUID id,
            UUID adoptionId,
            UUID evidenceId,
            AnalysisStatus status,
            AnalysisOutcome outcome,
            int proposed,
            int tooWeak,
            AnalysisFailure failure,
            Instant startedAt,
            Instant finishedAt) {

        public static AnalysisView of(EvidenceAnalysis a) {
            return new AnalysisView(a.getId(), a.getAdoptionId(), a.getEvidenceId(), a.getStatus(),
                    a.getOutcome(), a.getProposed(), a.getTooWeak(), a.getFailure(), a.getStartedAt(),
                    a.getFinishedAt());
        }
    }

    /**
     * « Prouvé » et « suggéré en attente » d'une norme adoptée. {@code provenPercent} est
     * la part des exigences qui portent une preuve, comme l'alignement global ;
     * {@code pendingPoints} les points que les suggestions en attente qui visent cette
     * norme ajouteraient si elles étaient toutes acceptées. Elles n'entrent jamais dans
     * {@code provenPercent}, qui est nul quand la norme ne compte aucune exigence.
     */
    public record AdoptionCompliance(
            UUID adoptionId,
            String standardCode,
            Integer provenPercent,
            int pendingPoints,
            int pendingSuggestions) {
    }

    /**
     * Ce que l'espace d'une norme montre : les suggestions en attente nées de ses
     * preuves, à décider sur place, et sa conformité prouvée / suggérée en attente.
     *
     * @param compliance nul si l'adoption est retirée : elle ne se mesure plus
     */
    public record AdoptionSuggestions(List<SuggestionView> pending, AdoptionCompliance compliance) {
    }

    public record SuggestionView(
            UUID id,
            SuggestionStatus status,
            UUID sourceEvidenceId,
            UUID documentId,
            String documentTitle,
            UUID documentVersionId,
            int documentVersionNumber,
            String documentVersionStatus,
            boolean documentSigned,
            String sourceStandardCode,
            String sourceClauseCode,
            String targetStandardCode,
            String targetClauseCode,
            CatalogueLinkType linkType,
            Integer linkConfidence,
            SuggestionVerdict verdict,
            Integer confidence,
            String justification,
            String passage,
            Integer passagePage,
            List<String> missing,
            boolean textTruncated,
            Instant createdAt,
            Instant decidedAt,
            RefusalReason refusalReason) {

        public static SuggestionView of(EvidenceSuggestion s) {
            Assessment a = s.getAssessment();
            var doc = s.getOrigin().document();
            return new SuggestionView(
                    s.getId(), s.getStatus(), s.getOrigin().evidenceId(),
                    doc.documentId(), doc.title(), doc.versionId(), doc.versionNumber(),
                    doc.versionStatus(), doc.signed(),
                    s.getOrigin().clause().standardCode(), s.getOrigin().clause().clauseCode(),
                    s.getTarget().clause().standardCode(), s.getTarget().clause().clauseCode(),
                    s.getTarget().linkType(),
                    s.getTarget().linkConfidence(),
                    a == null ? null : a.verdict(),
                    a == null ? null : a.confidence(),
                    a == null ? null : a.justification(),
                    a == null ? null : a.passage(),
                    a == null ? null : a.passagePage(),
                    a == null ? List.of() : a.missing(),
                    a != null && a.textTruncated(),
                    s.getCreatedAt(), s.getDecidedAt(), s.getRefusalReason());
        }
    }

    /** Les compteurs de l'en-tête : suggestions en attente, et leur verdict. */
    public record Counters(int pending, int pendingFits, int pendingPartial) {
    }

    /**
     * « Prouvé X % · suggéré en attente : +N points possibles ». {@code provenPercent}
     * est nul quand le périmètre ne compte aucune exigence.
     */
    public record Compliance(Integer provenPercent, Integer pendingPoints) {
    }

    public record Overview(
            List<SuggestionView> pending,
            List<SuggestionView> validated,
            List<SuggestionView> refused,
            List<SuggestionView> tooWeak,
            Counters counters,
            Compliance compliance,
            List<String> targetStandards) {
    }
}
