package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.common.CurrentUser;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.UUID;

/** Le client et l'acteur courants, lus du jeton validé (§18.2 #2), jamais d'un corps de requête. */
@Configuration
public class SuggestionContextProviders {

    @Bean
    public SuggestionPorts.TenantProvider suggestionTenantProvider() {
        return SuggestionContextProviders::currentTenant;
    }

    @Bean
    public SuggestionPorts.ActorProvider suggestionActorProvider() {
        return CurrentUser::requireUserId;
    }

    static UUID currentTenant() {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        return UUID.fromString(TenantContext.getTenantId());
    }
}
