package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.NormRequirements;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.Requirement;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.RequirementCatalog;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClausePorts.ClauseReader;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClausePorts.EvidenceLinker;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClausePorts.Located;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClausePorts.ReciprocalMatcher;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.StandardsCatalog.Adoption;
import com.openlab.qualitos.quality.standards.suggestion.domain.Candidate;
import com.openlab.qualitos.quality.standards.suggestion.domain.CandidateSelection;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Les normes adoptées qui partagent une clause, pour qu'une même pièce les prouve toutes
 * quand la personne le décide (ADR 0183).
 *
 * <p>Deux origines, toujours dites : une équivalence du catalogue, ou une proximité de texte
 * trouvée par l'IA, à vérifier. La recherche n'enregistre rien et ne coche rien.
 *
 * <p>Classe simple, sans annotation de cadre (CLAUDE.md §18.3).
 */
public class SharedClauseService {

    /** Un appel à l'IA par lot : au-delà, l'encodage des textes dépasserait le délai du proxy. */
    public static final int MAX_COMPARED = 5;

    public enum Origin { CATALOGUE, CLOSE_BY_AI }

    /** Une clause d'une autre norme adoptée, et les exigences que la pièce y prouverait. */
    public record SharedClause(UUID adoptionId, String standardCode, String standardName, String clauseCode,
                               String clauseTitle, Origin origin, List<Requirement> requirements) {
    }

    /**
     * @param shared    ce que le catalogue établit
     * @param toCompare les autres adoptions, à soumettre à {@link #compare} par lots
     */
    public record SharedClauses(List<SharedClause> shared, List<UUID> toCompare) {
    }

    /** Les exigences qu'une personne a choisies dans une norme. */
    public record Target(UUID adoptionId, List<UUID> requirementIds) {
    }

    private final SuggestionPorts.StandardsCatalog standards;
    private final RequirementCatalog requirements;
    private final ClauseReader clauses;
    private final SuggestionPorts.CatalogueLinks catalogue;
    private final ReciprocalMatcher matcher;
    private final EvidenceLinker linker;
    private final SuggestionPorts.ActorProvider actors;

    public SharedClauseService(SuggestionPorts.StandardsCatalog standards, RequirementCatalog requirements,
                               ClauseReader clauses, SuggestionPorts.CatalogueLinks catalogue,
                               ReciprocalMatcher matcher, EvidenceLinker linker,
                               SuggestionPorts.ActorProvider actors) {
        this.standards = Objects.requireNonNull(standards);
        this.requirements = Objects.requireNonNull(requirements);
        this.clauses = Objects.requireNonNull(clauses);
        this.catalogue = Objects.requireNonNull(catalogue);
        this.matcher = Objects.requireNonNull(matcher);
        this.linker = Objects.requireNonNull(linker);
        this.actors = Objects.requireNonNull(actors);
    }

    /** Les équivalences du catalogue, sans appel à l'IA. */
    public SharedClauses find(UUID adoptionId, UUID requirementId) {
        Located located = clauses.locate(adoptionId, requirementId)
                .orElseThrow(() -> new SuggestionNotFoundException("Exigence", requirementId));
        Map<String, Adoption> byCode = new LinkedHashMap<>();
        standards.activeAdoptions().forEach(a -> byCode.putIfAbsent(a.standardCode(), a));

        List<SharedClause> shared = new ArrayList<>();
        for (Candidate c : CandidateSelection.select(located.clause(), located.requirement(),
                catalogue.linksAmong(byCode.keySet()), byCode.keySet()).proposable()) {
            Adoption other = byCode.get(c.target().standardCode());
            List<Requirement> covered = clauses.requirementsUnder(other.adoptionId(), c.target().clauseCode());
            if (!covered.isEmpty()) {
                shared.add(new SharedClause(other.adoptionId(), other.standardCode(), other.standardName(),
                        c.target().clauseCode(), covered.getFirst().clauseTitle(), Origin.CATALOGUE, covered));
            }
        }
        if (!normOf(adoptionId).aiTextAllowed()) {
            return new SharedClauses(List.copyOf(shared), List.of());
        }
        List<UUID> toCompare = byCode.values().stream()
                .filter(a -> !a.standardCode().equals(located.clause().standardCode()))
                .map(Adoption::adoptionId)
                .filter(id -> shared.stream().noneMatch(s -> s.adoptionId().equals(id)))
                .toList();
        return new SharedClauses(List.copyOf(shared), toCompare);
    }

    /**
     * Les clauses proches de celle-ci dans ces adoptions. Une norme fermée à l'IA n'y est
     * jamais envoyée (ADR 0182), qu'elle soit celle de départ ou une norme à comparer.
     */
    public List<SharedClause> compare(UUID adoptionId, UUID requirementId, List<UUID> otherAdoptionIds) {
        NormRequirements norm = normOf(adoptionId);
        if (norm.requirements().stream().noneMatch(r -> r.id().equals(requirementId))) {
            throw new SuggestionNotFoundException("Exigence", requirementId);
        }
        if (!norm.aiTextAllowed()) {
            return List.of();
        }
        Map<UUID, Adoption> active = standards.activeAdoptions().stream()
                .collect(Collectors.toMap(Adoption::adoptionId, Function.identity()));
        Map<UUID, List<Requirement>> others = new LinkedHashMap<>();
        otherAdoptionIds.stream().distinct()
                .filter(id -> !id.equals(adoptionId) && active.containsKey(id))
                .forEach(id -> requirements.requirementsOf(id)
                        .filter(other -> other.aiTextAllowed() && !other.requirements().isEmpty())
                        .ifPresent(other -> others.put(id, other.requirements())));
        if (others.isEmpty()) {
            return List.of();
        }
        Map<UUID, UUID> matches = matcher.match(requirementId, norm.requirements(), others);
        List<SharedClause> close = new ArrayList<>();
        others.forEach((id, candidates) -> candidates.stream()
                .filter(r -> r.id().equals(matches.get(id)))
                .findFirst()
                .ifPresent(r -> close.add(new SharedClause(id, active.get(id).standardCode(),
                        active.get(id).standardName(), r.code(), r.clauseTitle(), Origin.CLOSE_BY_AI, List.of(r)))));
        return close;
    }

    /** Lie la pièce aux exigences choisies ; rend le nombre de preuves créées. */
    public int link(UUID documentId, String note, List<Target> targets) {
        UUID actor = actors.requireActorId();
        String kept = note == null || note.isBlank() ? null : note.strip();
        return targets.stream()
                .mapToInt(t -> linker.link(t.adoptionId(), t.requirementIds(), documentId, kept, actor))
                .sum();
    }

    private NormRequirements normOf(UUID adoptionId) {
        return requirements.requirementsOf(adoptionId)
                .orElseThrow(() -> new SuggestionNotFoundException("Adoption", adoptionId));
    }
}
