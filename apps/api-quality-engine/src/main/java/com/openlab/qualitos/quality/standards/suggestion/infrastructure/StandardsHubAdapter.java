package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.standards.AdoptionStatus;
import com.openlab.qualitos.quality.standards.EvidenceType;
import com.openlab.qualitos.quality.standards.StandardsDto;
import com.openlab.qualitos.quality.standards.StandardsService;
import com.openlab.qualitos.quality.standards.TenantStandardNotFoundException;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStateException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Le Standards Hub vu du module : adoptions, clauses, couverture et pose des
 * preuves passent par l'API publique de {@link StandardsService}, inchangée.
 * Le calcul de conformité reste le sien ; ce module ne fait que le lire.
 */
@Component
public class StandardsHubAdapter implements SuggestionPorts.SourceEvidenceLookup,
        SuggestionPorts.StandardsCatalog, SuggestionPorts.EvidenceAttacher,
        RequirementProposalPorts.RequirementCatalog {

    /** Un client adopte quelques normes, pas des centaines : une page suffit. */
    static final int MAX_ADOPTIONS = 500;

    private final StandardsService standards;

    public StandardsHubAdapter(StandardsService standards) {
        this.standards = standards;
    }

    // ---------------------------------------------------------------- la preuve

    @Override
    public Optional<SourceEvidence> find(UUID adoptionId, UUID evidenceId) {
        List<StandardsDto.EvidenceResponse> evidence;
        StandardsDto.AdoptionResponse adoption;
        try {
            adoption = standards.getAdoption(adoptionId);
            evidence = standards.listEvidence(adoptionId);
        } catch (TenantStandardNotFoundException unknown) {
            return Optional.empty();
        }
        Optional<StandardsDto.EvidenceResponse> found = evidence.stream()
                .filter(e -> e.id().equals(evidenceId)).findFirst();
        if (found.isEmpty()) {
            return Optional.empty();
        }
        StandardsDto.EvidenceResponse ev = found.get();
        StandardsDto.StandardDetail standard = standards.getStandard(adoption.standardId());
        return clauseOfRequirement(standard, ev.requirementId())
                .map(clause -> {
                    ClauseKey clauseKey = new ClauseKey(adoption.standardCode(), clause.code());
                    return new SourceEvidence(ev.id(), adoptionId, clauseKey,
                            requirementKey(standard, clause, ev.requirementId(), clauseKey),
                            ev.evidenceType() == EvidenceType.DOCUMENT ? ev.evidenceRefId() : null);
                });
    }

    /** Le code de l'exigence, sauf s'il est aussi celui d'une clause : le catalogue désigne alors la clause. */
    private static ClauseKey requirementKey(StandardsDto.StandardDetail standard, StandardsDto.ClauseDetail clause,
                                            UUID requirementId, ClauseKey clauseKey) {
        return clause.requirements().stream()
                .filter(r -> r.id().equals(requirementId))
                .map(StandardsDto.RequirementDetail::code)
                .filter(code -> clauseByCode(standard, code).isEmpty())
                .findFirst()
                .map(code -> new ClauseKey(clauseKey.standardCode(), code))
                .orElse(clauseKey);
    }

    // ---------------------------------------------------------------- le référentiel

    @Override
    public List<Adoption> activeAdoptions() {
        return standards.listAdoptions(null, PageRequest.of(0, MAX_ADOPTIONS)).getContent().stream()
                .filter(a -> a.status() != AdoptionStatus.WITHDRAWN)
                .map(a -> new Adoption(a.id(), a.standardCode(), a.standardName()))
                .toList();
    }

    @Override
    public Optional<ClauseText> findClause(UUID adoptionId, String code) {
        StandardsDto.AdoptionResponse adoption;
        try {
            adoption = standards.getAdoption(adoptionId);
        } catch (TenantStandardNotFoundException unknown) {
            return Optional.empty();
        }
        StandardsDto.StandardDetail standard = standards.getStandard(adoption.standardId());
        // Ce texte part à l'IA : une norme importée sans attestation n'en donne aucun (ADR 0182).
        if (!standard.aiTextAllowed()) {
            return Optional.empty();
        }
        return byCode(standard, code)
                .map(c -> new ClauseText(c.code(), c.title(), c.description(),
                        c.requirements().stream().map(StandardsDto.RequirementDetail::text).toList()));
    }

    @Override
    public Optional<RequirementProposalPorts.NormRequirements> requirementsOf(UUID adoptionId) {
        StandardsDto.AdoptionResponse adoption;
        try {
            adoption = standards.getAdoption(adoptionId);
        } catch (TenantStandardNotFoundException unknown) {
            return Optional.empty();
        }
        StandardsDto.StandardDetail standard = standards.getStandard(adoption.standardId());
        return Optional.of(new RequirementProposalPorts.NormRequirements(standard.aiTextAllowed(),
                standard.sections().stream()
                .flatMap(s -> s.clauses().stream())
                .flatMap(c -> c.requirements().stream().map(r -> new RequirementProposalPorts.Requirement(
                        r.id(), r.code(), c.title(), r.text())))
                .toList()));
    }

    @Override
    public Compliance compliance(UUID adoptionId) {
        StandardsDto.AlignmentReport report = standards.computeAlignment(adoptionId);
        Set<UUID> covered = standards.listEvidence(adoptionId).stream()
                .map(StandardsDto.EvidenceResponse::requirementId)
                .collect(Collectors.toSet());
        Map<String, Set<UUID>> byClause = new HashMap<>();
        Map<String, Set<UUID>> byRequirement = new HashMap<>();
        for (StandardsDto.SectionDetail section : standards.getStandard(report.standardId()).sections()) {
            for (StandardsDto.ClauseDetail clause : section.clauses()) {
                Set<UUID> ofClause = byClause.computeIfAbsent(clause.code(), code -> new HashSet<>());
                for (StandardsDto.RequirementDetail requirement : clause.requirements()) {
                    Set<UUID> itself = covered.contains(requirement.id()) ? Set.of() : Set.of(requirement.id());
                    ofClause.addAll(itself);
                    byRequirement.putIfAbsent(requirement.code(), itself);
                }
            }
        }
        // Même priorité que la pose des preuves : la clause d'abord, l'exigence à défaut.
        Map<String, Set<UUID>> uncovered = new HashMap<>(byRequirement);
        uncovered.putAll(byClause);
        return new Compliance(report.totalRequirements(), report.coveredRequirements(), Map.copyOf(uncovered));
    }

    // ---------------------------------------------------------------- la pose des preuves

    @Override
    public int attach(UUID adoptionId, String code, UUID documentId, String note, UUID actorId) {
        StandardsDto.AdoptionResponse adoption;
        try {
            adoption = standards.getAdoption(adoptionId);
        } catch (TenantStandardNotFoundException unknown) {
            throw new SuggestionNotFoundException("Adoption", adoptionId);
        }
        if (adoption.status() == AdoptionStatus.WITHDRAWN) {
            throw new SuggestionStateException("La norme visée a été abandonnée : aucune preuve ne s'y rattache plus");
        }
        StandardsDto.ClauseDetail clause = byCode(standards.getStandard(adoption.standardId()), code)
                .orElseThrow(() -> new SuggestionStateException(
                        "La clause " + code + " n'existe plus dans la norme visée"));
        // Une exigence déjà prouvée par ce document est sautée : le Standards Hub
        // refuserait le doublon, et une pose manuelle antérieure ne doit pas faire
        // échouer toute l'acceptation.
        Set<UUID> alreadyLinked = standards.listEvidence(adoptionId).stream()
                .filter(e -> documentId.equals(e.evidenceRefId()))
                .map(StandardsDto.EvidenceResponse::requirementId)
                .collect(Collectors.toSet());
        int created = 0;
        for (StandardsDto.RequirementDetail requirement : clause.requirements()) {
            if (alreadyLinked.contains(requirement.id())
                    || standards.isSameFileLinked(adoptionId, requirement.id(), documentId)) {
                continue;
            }
            standards.linkEvidence(adoptionId, new StandardsDto.LinkEvidenceRequest(
                    requirement.id(), EvidenceType.DOCUMENT, documentId, null, note, actorId));
            created++;
        }
        return created;
    }

    // ---------------------------------------------------------------- arbre de la norme

    /** Ce qu'un code du catalogue désigne : une clause, à défaut une exigence, rendue alors seule dans sa clause. */
    private static Optional<StandardsDto.ClauseDetail> byCode(StandardsDto.StandardDetail standard, String code) {
        return clauseByCode(standard, code).or(() -> requirementByCode(standard, code));
    }

    private static Optional<StandardsDto.ClauseDetail> requirementByCode(StandardsDto.StandardDetail standard,
                                                                         String code) {
        return standard.sections().stream().flatMap(s -> s.clauses().stream())
                .flatMap(c -> c.requirements().stream()
                        .filter(r -> r.code().equals(code))
                        .map(r -> new StandardsDto.ClauseDetail(c.id(), r.code(), c.title(), null, c.orderIndex(),
                                List.of(r))))
                .findFirst();
    }

    private static Optional<StandardsDto.ClauseDetail> clauseByCode(StandardsDto.StandardDetail standard,
                                                                    String code) {
        return standard.sections().stream().flatMap(s -> s.clauses().stream())
                .filter(c -> c.code().equals(code)).findFirst();
    }

    private static Optional<StandardsDto.ClauseDetail> clauseOfRequirement(StandardsDto.StandardDetail standard,
                                                                          UUID requirementId) {
        return standard.sections().stream().flatMap(s -> s.clauses().stream())
                .filter(c -> c.requirements().stream().anyMatch(r -> r.id().equals(requirementId)))
                .findFirst();
    }
}
