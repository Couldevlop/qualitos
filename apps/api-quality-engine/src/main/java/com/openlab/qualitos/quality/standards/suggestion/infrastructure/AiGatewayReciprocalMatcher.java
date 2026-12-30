package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.Requirement;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClausePorts;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Le rapprochement réciproque, demandé à la passerelle IA en un seul appel (ADR 0183). */
@Component
public class AiGatewayReciprocalMatcher implements SharedClausePorts.ReciprocalMatcher {

    private final AiGatewayClient gateway;

    public AiGatewayReciprocalMatcher(AiGatewayClient gateway) {
        this.gateway = gateway;
    }

    @Override
    public Map<UUID, UUID> match(UUID requirementId, List<Requirement> norm, Map<UUID, List<Requirement>> others) {
        Map<String, Map<String, String>> texts = new LinkedHashMap<>();
        others.forEach((adoption, requirements) ->
                texts.put(adoption.toString(), AiGatewayRequirementRanker.textsOf(requirements)));
        Map<UUID, UUID> matches = new LinkedHashMap<>();
        gateway.matchRequirement(requirementId.toString(), AiGatewayRequirementRanker.textsOf(norm), texts)
                .forEach((adoption, requirement) -> {
                    // L'IA ne répond que sur ce qu'on lui a donné.
                    if (texts.getOrDefault(adoption, Map.of()).containsKey(requirement)) {
                        matches.put(UUID.fromString(adoption), UUID.fromString(requirement));
                    }
                });
        return matches;
    }
}
