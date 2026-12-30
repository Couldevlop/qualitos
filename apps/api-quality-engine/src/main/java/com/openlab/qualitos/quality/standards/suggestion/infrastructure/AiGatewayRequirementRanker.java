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

    /**
     * L'exigence la plus longue des normes livrées fait 269 caractères ; un référentiel
     * propre au client peut en porter de bien plus longues.
     */
    static final int MAX_TEXT = 1_000;

    private final AiGatewayClient gateway;

    public AiGatewayRequirementRanker(AiGatewayClient gateway) {
        this.gateway = gateway;
    }

    @Override
    public List<UUID> closest(String documentOpening, List<Requirement> requirements, int limit) {
        Map<String, String> texts = textsOf(requirements);
        return gateway.rankRequirements(documentOpening, texts, limit).stream()
                .filter(texts::containsKey).map(UUID::fromString).toList();
    }

    /** Le texte comparé d'une exigence, précédé du titre de sa clause, par identifiant. */
    static Map<String, String> textsOf(List<Requirement> requirements) {
        Map<String, String> texts = new LinkedHashMap<>();
        requirements.forEach(r -> texts.put(r.id().toString(), clip(r.clauseTitle() + ". " + r.text())));
        return texts;
    }

    private static String clip(String text) {
        return text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT);
    }
}
