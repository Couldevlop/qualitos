package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.domain.Assessment;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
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

    /** Le résultat d'une analyse de preuve. */
    public enum AnalysisOutcome {
        /** Au moins une suggestion attend une décision. */
        PROPOSED,
        /** Des clauses candidates existaient, l'IA n'a rien trouvé de recevable. */
        NOTHING_TO_PROPOSE,
        /** Le catalogue ne relie la clause à aucune clause d'une autre norme adoptée. */
        NO_CANDIDATE,
        /** La preuve n'est pas un document de la GED. */
        NOT_A_DOCUMENT,
        /** Le document n'a pas de version lisible (format, fichier retiré, texte vide). */
        DOCUMENT_UNREADABLE
    }

    public record AnalysisResult(AnalysisOutcome outcome, int proposed, int tooWeak) {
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
