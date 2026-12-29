package com.openlab.qualitos.quality.standards.normimport.infrastructure;

import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.standards.Standard;
import com.openlab.qualitos.quality.standards.StandardClause;
import com.openlab.qualitos.quality.standards.StandardRepository;
import com.openlab.qualitos.quality.standards.StandardRequirement;
import com.openlab.qualitos.quality.standards.StandardSection;
import com.openlab.qualitos.quality.standards.StandardStatus;
import com.openlab.qualitos.quality.standards.StandardsDto;
import com.openlab.qualitos.quality.standards.StandardsService;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts;
import com.openlab.qualitos.quality.standards.normimport.domain.ImportedNorm;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Le Standards Hub vu de l'import : la norme y entre au nom du client, puis s'adopte par le chemin ordinaire. */
@Component
public class StandardsHubNormRegistry implements NormImportPorts.NormRegistry {

    private final StandardRepository standards;
    private final StandardsService hub;

    public StandardsHubNormRegistry(StandardRepository standards, StandardsService hub) {
        this.standards = standards;
        this.hub = hub;
    }

    @Override
    public boolean codeInUse(String code) {
        return standards.existsVisibleByCode(code, requireTenantId());
    }

    @Override
    public NormImportPorts.Registered register(ImportedNorm norm, NormImportPorts.Attestation attestation) {
        Standard standard = new Standard();
        standard.setOwnerTenantId(requireTenantId());
        standard.setCode(norm.code());
        standard.setFullName(norm.name());
        standard.setCurrentVersion(norm.version());
        standard.setPublisher(orNull(norm.publisher()));
        standard.setCertificationBodyRequired(false);
        standard.setStatus(StandardStatus.PUBLISHED);
        standard.setImportedBy(attestation.actorId());
        standard.setImportedAt(attestation.at());
        standard.setAiTextAllowed(attestation.aiTextAllowed());
        norm.sections().forEach(s -> standard.getSections().add(section(standard, s)));
        Standard saved = standards.save(standard);
        StandardsDto.AdoptionResponse adoption = hub.adopt(
                new StandardsDto.AdoptRequest(saved.getId(), null, null, null, null));
        return new NormImportPorts.Registered(saved.getId(), adoption.id());
    }

    private static StandardSection section(Standard standard, ImportedNorm.Section source) {
        StandardSection section = new StandardSection();
        section.setStandard(standard);
        section.setCode(source.code());
        section.setTitle(source.title());
        section.setOrderIndex(standard.getSections().size());
        source.clauses().forEach(c -> section.getClauses().add(clause(section, c)));
        return section;
    }

    private static StandardClause clause(StandardSection section, ImportedNorm.Clause source) {
        StandardClause clause = new StandardClause();
        clause.setSection(section);
        clause.setCode(source.code());
        clause.setTitle(source.title());
        clause.setOrderIndex(section.getClauses().size());
        source.requirements().forEach(r -> clause.getRequirements().add(requirement(clause, r)));
        return clause;
    }

    private static StandardRequirement requirement(StandardClause clause, ImportedNorm.Requirement source) {
        StandardRequirement requirement = new StandardRequirement();
        requirement.setClause(clause);
        requirement.setCode(source.code());
        requirement.setText(source.text());
        requirement.setObligation(source.obligation());
        requirement.setEvidenceTypes(orNull(source.evidence()));
        requirement.setRiskIfMissing(source.risk());
        requirement.setOrderIndex(clause.getRequirements().size());
        return requirement;
    }

    private static String orNull(String value) {
        return value.isEmpty() ? null : value;
    }

    private static UUID requireTenantId() {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        return UUID.fromString(TenantContext.getTenantId());
    }
}
