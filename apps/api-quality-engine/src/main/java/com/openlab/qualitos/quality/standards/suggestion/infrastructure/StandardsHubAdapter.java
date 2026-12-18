package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.standards.AdoptionStatus;
import com.openlab.qualitos.quality.standards.EvidenceType;
import com.openlab.qualitos.quality.standards.StandardsDto;
import com.openlab.qualitos.quality.standards.StandardsService;
import com.openlab.qualitos.quality.standards.TenantStandardNotFoundException;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStateException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.HashMap;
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
        SuggestionPorts.StandardsCatalog, SuggestionPorts.EvidenceAttacher {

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
        return clauseOfRequirement(standards.getStandard(adoption.standardId()), ev.requirementId())
                .map(clause -> new SourceEvidence(ev.id(), adoptionId,
                        new ClauseKey(adoption.standardCode(), clause.code()),
                        ev.evidenceType() == EvidenceType.DOCUMENT ? ev.evidenceRefId() : null));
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
    public Optional<ClauseText> findClause(UUID adoptionId, String clauseCode) {
        StandardsDto.AdoptionResponse adoption;
        try {
            adoption = standards.getAdoption(adoptionId);
        } catch (TenantStandardNotFoundException unknown) {
            return Optional.empty();
        }
        return clauseByCode(standards.getStandard(adoption.standardId()), clauseCode)
                .map(c -> new ClauseText(c.code(), c.title(), c.description(),
                        c.requirements().stream().map(StandardsDto.RequirementDetail::text).toList()));
    }

    @Override
    public Compliance compliance(UUID adoptionId) {
        StandardsDto.AlignmentReport report = standards.computeAlignment(adoptionId);
        Map<String, Integer> uncovered = new HashMap<>();
        for (StandardsDto.SectionAlignment section : report.sections()) {
            for (StandardsDto.ClauseAlignment clause : section.clauses()) {
                uncovered.merge(clause.clauseCode(), clause.totalRequirements() - clause.coveredRequirements(),
                        Integer::sum);
            }
        }
        return new Compliance(report.totalRequirements(), report.coveredRequirements(), Map.copyOf(uncovered));
    }

    // ---------------------------------------------------------------- la pose des preuves

    @Override
    public int attach(UUID adoptionId, String clauseCode, UUID documentId, String note, UUID actorId) {
        StandardsDto.AdoptionResponse adoption;
        try {
            adoption = standards.getAdoption(adoptionId);
        } catch (TenantStandardNotFoundException unknown) {
            throw new SuggestionNotFoundException("Adoption", adoptionId);
        }
        if (adoption.status() == AdoptionStatus.WITHDRAWN) {
            throw new SuggestionStateException("La norme visée a été abandonnée : aucune preuve ne s'y rattache plus");
        }
        StandardsDto.ClauseDetail clause = clauseByCode(standards.getStandard(adoption.standardId()), clauseCode)
                .orElseThrow(() -> new SuggestionStateException(
                        "La clause " + clauseCode + " n'existe plus dans la norme visée"));
        // Une exigence déjà prouvée par ce document est sautée : le Standards Hub
        // refuserait le doublon, et une pose manuelle antérieure ne doit pas faire
        // échouer toute l'acceptation.
        Set<UUID> alreadyLinked = standards.listEvidence(adoptionId).stream()
                .filter(e -> documentId.equals(e.evidenceRefId()))
                .map(StandardsDto.EvidenceResponse::requirementId)
                .collect(Collectors.toSet());
        int created = 0;
        for (StandardsDto.RequirementDetail requirement : clause.requirements()) {
            if (alreadyLinked.contains(requirement.id())) {
                continue;
            }
            standards.linkEvidence(adoptionId, new StandardsDto.LinkEvidenceRequest(
                    requirement.id(), EvidenceType.DOCUMENT, documentId, null, note, actorId));
            created++;
        }
        return created;
    }

    // ---------------------------------------------------------------- arbre de la norme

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
