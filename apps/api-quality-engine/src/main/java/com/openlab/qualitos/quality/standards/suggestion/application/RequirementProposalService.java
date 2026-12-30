package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.FileTextReader;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.NormRequirements;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.Requirement;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.RequirementCatalog;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.RequirementRanker;
import com.openlab.qualitos.quality.standards.suggestion.domain.CitedClauses;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentOpening;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Propose, au dépôt d'une preuve, les exigences de la norme ouverte dont le document est
 * le plus proche (ADR 0181).
 *
 * <p>Rien n'est lié ni enregistré ici : la personne choisit, puis le rattachement passe par
 * le chemin ordinaire. La proposition ne dit pas que le document répond à l'exigence : même
 * un document sans rapport avec la norme a des exigences « les plus proches ».
 *
 * <p>Classe simple, sans annotation de cadre (CLAUDE.md §18.3).
 */
public class RequirementProposalService {

    /** Au-delà de trois, la liste complète de la norme se lit aussi vite. */
    static final int LIMIT = 3;

    /** {@code AI_NOT_ALLOWED} : le texte de cette norme importée ne doit pas être envoyé à l'IA (ADR 0182). */
    public enum Outcome { PROPOSED, DOCUMENT_UNREADABLE, AI_NOT_ALLOWED }

    /**
     * Les exigences proposées et le titre lu pour les trouver : d'abord celles dont le document
     * cite la clause ({@code citedIds}), puis les plus proches par le texte.
     */
    public record Proposal(Outcome outcome, String documentTitle, List<Requirement> requirements,
                           List<UUID> citedIds) {
    }

    private final RequirementCatalog catalog;
    private final SuggestionPorts.DocumentContentReader documents;
    private final FileTextReader files;
    private final RequirementRanker ranker;

    public RequirementProposalService(RequirementCatalog catalog, SuggestionPorts.DocumentContentReader documents,
                                      FileTextReader files, RequirementRanker ranker) {
        this.catalog = Objects.requireNonNull(catalog);
        this.documents = Objects.requireNonNull(documents);
        this.files = Objects.requireNonNull(files);
        this.ranker = Objects.requireNonNull(ranker);
    }

    /** Pour un document déjà dans la GED, lu dans sa version en vigueur. */
    public Proposal forDocument(UUID adoptionId, UUID documentId) {
        NormRequirements norm = requirementsOf(adoptionId);
        if (!norm.aiTextAllowed()) {
            return new Proposal(Outcome.AI_NOT_ALLOWED, "", List.of(), List.of());
        }
        return documents.read(documentId)
                .map(content -> propose(norm.requirements(), content.ref().title(), content.pages()))
                .orElseGet(() -> unreadable(""));
    }

    /** Pour un fichier pas encore déposé : il est lu, puis oublié. */
    public Proposal forFile(UUID adoptionId, String fileName, String contentType, byte[] content) {
        NormRequirements norm = requirementsOf(adoptionId);
        if (!norm.aiTextAllowed()) {
            return new Proposal(Outcome.AI_NOT_ALLOWED, "", List.of(), List.of());
        }
        String title = DocumentOpening.titleOfFile(fileName);
        return files.read(contentType, content)
                .map(pages -> propose(norm.requirements(), title, pages))
                .orElseGet(() -> unreadable(title));
    }

    private NormRequirements requirementsOf(UUID adoptionId) {
        return catalog.requirementsOf(adoptionId)
                .orElseThrow(() -> new SuggestionNotFoundException("Adoption", adoptionId));
    }

    private Proposal propose(List<Requirement> requirements, String title, List<String> pages) {
        DocumentOpening opening = DocumentOpening.of(title, pages);
        if (requirements.isEmpty()) {
            return proposed(opening, List.of(), List.of());
        }
        List<Requirement> cited = citedBy(opening, requirements);
        if (cited.size() == LIMIT) {
            return proposed(opening, cited, cited);
        }
        Map<UUID, Requirement> byId = requirements.stream()
                .collect(Collectors.toMap(Requirement::id, Function.identity()));
        Stream<Requirement> closest = ranker.closest(opening.text(), requirements, LIMIT).stream()
                .map(byId::get).filter(Objects::nonNull);
        return proposed(opening, cited, Stream.concat(cited.stream(), closest).distinct().limit(LIMIT).toList());
    }

    private static List<Requirement> citedBy(DocumentOpening opening, List<Requirement> requirements) {
        return CitedClauses.in(opening).codes().stream()
                .flatMap(code -> requirements.stream().filter(r -> CitedClauses.covers(code, r.code())))
                .distinct().limit(LIMIT).toList();
    }

    private static Proposal proposed(DocumentOpening opening, List<Requirement> cited, List<Requirement> all) {
        return new Proposal(Outcome.PROPOSED, opening.title(), all, cited.stream().map(Requirement::id).toList());
    }

    private static Proposal unreadable(String title) {
        return new Proposal(Outcome.DOCUMENT_UNREADABLE, title, List.of(), List.of());
    }
}
