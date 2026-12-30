package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLink;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentExcerpt;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentRef;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestion;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionVerdict;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Les ports sortants du cas d'usage, déclarés par celui qui s'en sert
 * (CLAUDE.md §18.3, règle 3) et réalisés dans {@code infrastructure/}.
 */
public final class SuggestionPorts {

    private SuggestionPorts() {
    }

    /** Le client courant, lu du jeton validé — jamais d'un corps de requête. */
    public interface TenantProvider {
        UUID requireTenantId();
    }

    /** La personne qui décide, lue du jeton validé. */
    public interface ActorProvider {
        UUID requireActorId();
    }

    /** La preuve d'où part l'analyse, telle que le Standards Hub l'a enregistrée. */
    public interface SourceEvidenceLookup {

        /**
         * @param clause      la clause qui contient l'exigence prouvée
         * @param requirement l'exigence prouvée, telle que le catalogue la désigne ; égale à
         *                    {@code clause} quand son code est aussi celui d'une clause
         * @param documentId  le document de la GED que la preuve désigne, ou
         *                    {@code null} si ce n'est pas une preuve de type document
         */
        record SourceEvidence(UUID evidenceId, UUID adoptionId, ClauseKey clause, ClauseKey requirement,
                              UUID documentId) {
        }

        /** Vide si la preuve n'existe pas, ou pas dans cette adoption du client courant. */
        Optional<SourceEvidence> find(UUID adoptionId, UUID evidenceId);
    }

    /** Les normes adoptées par le client, leurs clauses et leur couverture actuelle. */
    public interface StandardsCatalog {

        record Adoption(UUID adoptionId, String standardCode, String standardName) {
        }

        /** Le texte d'une clause, ou d'une seule exigence : ce que l'IA compare au document. */
        record ClauseText(String code, String title, String description, List<String> requirements) {
        }

        /**
         * La couverture d'une adoption au sens du calcul de conformité existant :
         * une exigence est prouvée dès qu'une preuve lui est rattachée.
         *
         * @param uncoveredByCode les exigences encore non prouvées que désigne chaque code de
         *                        clause ou d'exigence
         */
        record Compliance(int totalRequirements, int coveredRequirements, Map<String, Set<UUID>> uncoveredByCode) {
        }

        /** Les adoptions en cours ou certifiées : une adoption retirée ne reçoit plus de preuve. */
        List<Adoption> activeAdoptions();

        /** La clause de ce code dans la norme de l'adoption, à défaut l'exigence de ce code. */
        Optional<ClauseText> findClause(UUID adoptionId, String code);

        Compliance compliance(UUID adoptionId);

        /** Vrai si ce document prouve déjà toutes les exigences que ce code désigne dans l'adoption. */
        boolean isProvenBy(UUID adoptionId, String code, UUID documentId);
    }

    /** Le catalogue de correspondances entre clauses (table {@code norm_clause_mapping}). */
    public interface CatalogueLinks {

        /** Les liens Équivalente, Couvre et Liée entre ces normes ; « Cite » n'en fait pas partie. */
        List<CatalogueLink> linksAmong(Set<String> standardCodes);
    }

    /** Le texte de la version d'un document de la GED. */
    public interface DocumentContentReader {

        /**
         * @param pages     le texte, page par page quand le format en connaît
         * @param paginated faux pour un texte saisi ou un traitement de texte : il n'y
         *                  a alors pas de numéro de page à citer
         */
        record DocumentContent(DocumentRef ref, List<String> pages, boolean paginated) {
        }

        /** Vide si le document est introuvable, sans version, d'un format illisible ou sans texte. */
        Optional<DocumentContent> read(UUID documentId);
    }

    /** L'IA, appelée par la passerelle du moteur : elle ne juge que les candidats qu'on lui donne. */
    public interface EvidenceAssessor {

        record CandidateClause(String key, ClauseKey clause, CatalogueLinkType linkType,
                               StandardsCatalog.ClauseText text) {
        }

        record Request(String documentTitle, List<String> pages, ClauseKey sourceClause,
                       StandardsCatalog.ClauseText sourceText, List<CandidateClause> candidates) {
        }

        record RawAssessment(String candidateKey, SuggestionVerdict verdict, int confidence,
                             String justification, String passage, List<String> missing) {
        }

        /**
         * Ce que l'IA a réellement lu, et ce qu'elle en a conclu.
         *
         * @param conclusive vrai quand la réponse vaut pour cette version du document : l'IA a
         *                   répondu, ou la passerelle a refusé ce contenu même. Faux quand l'IA
         *                   n'a pas été sollicitée ou que le refus ne tient pas au contenu (accès,
         *                   débit) : une analyse ultérieure doit alors pouvoir la solliciter.
         */
        record Outcome(DocumentExcerpt excerpt, List<RawAssessment> assessments, boolean conclusive) {
        }

        Outcome assess(Request request);
    }

    /** Pose les preuves ordinaires du Standards Hub quand une suggestion est acceptée. */
    public interface EvidenceAttacher {

        /**
         * Rattache le document à chaque exigence de la clause de ce code, à défaut à la
         * seule exigence de ce code, dans l'adoption visée.
         *
         * @return le nombre de preuves créées (une exigence déjà prouvée par ce document est sautée)
         */
        int attach(UUID adoptionId, String code, UUID documentId, String note, UUID actorId);
    }

    /**
     * Le fil de fond des analyses. La demande rend la main tout de suite ; l'analyse
     * (lecture du document, appel de l'IA, enregistrement) s'exécute ici, bornée pour
     * tous et par client. Le fil de fond n'hérite d'aucun contexte : la réalisation pose
     * le client et l'acteur de la demande pour la durée du travail, puis les retire.
     */
    public interface AnalysisExecutor {

        /** La réponse du fil de fond à une demande. */
        enum Admission {
            /** Le travail est confié. */
            ACCEPTED,
            /** Le client occupe déjà toutes ses places : rien n'est lancé. */
            TENANT_BUSY,
            /** Toutes les places sont prises : rien n'est lancé. */
            FULL
        }

        Admission submit(UUID tenantId, UUID analysisId, Runnable work);
    }

    /** Le journal d'audit : qui, quand, motif, version du document. */
    public interface AuditTrail {
        void recordDecision(EvidenceSuggestion decided, int evidenceCreated);
    }
}
