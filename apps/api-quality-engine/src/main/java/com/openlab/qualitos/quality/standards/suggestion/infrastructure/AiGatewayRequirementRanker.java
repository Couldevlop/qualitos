package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.Requirement;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Le classement par proximité, demandé à la passerelle IA (ADR 0181). */
@Component
public class AiGatewayRequirementRanker implements RequirementProposalPorts.RequirementRanker {

    private final AiGatewayClient gateway;

    public AiGatewayRequirementRanker(AiGatewayClient gateway) {
        this.gateway = gateway;
    }

    @Override
    public List<UUID> closest(String documentOpening, List<Requirement> requirements, int limit) {
        Map<String, String> texts = new LinkedHashMap<>();
        requirements.forEach(r -> texts.put(r.id().toString(), r.clauseTitle() + ". " + r.text()));
        return gateway.rankRequirements(documentOpening, texts, limit).stream()
                .filter(texts::containsKey).map(UUID::fromString).toList();
    }
}
