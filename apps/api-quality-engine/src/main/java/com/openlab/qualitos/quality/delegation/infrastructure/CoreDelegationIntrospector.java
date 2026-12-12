package com.openlab.qualitos.quality.delegation.infrastructure;

import com.openlab.qualitos.quality.delegation.application.DelegationPorts.Introspection;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.Introspector;
import com.openlab.qualitos.quality.delegation.domain.DelegatedPrincipal;
import com.openlab.qualitos.quality.delegation.domain.DelegationScope;
import com.openlab.qualitos.quality.delegation.domain.DelegationUnavailableException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.UUID;

/**
 * L'introspection d'une requête déléguée auprès d'{@code api-core}
 * ({@code GET /api/v1/delegation/introspect}, ADR 0158 §4).
 *
 * <p>Les deux jetons de la requête sont propagés tels quels : {@code api-core}
 * refait toute la vérification, le moteur ne détient pas la clé de signature.
 * Pas de cache : la reprise par le client vaut pour la requête suivante.
 *
 * <p><b>Échec fermé.</b> Sans adresse d'{@code api-core}, sur une erreur de
 * transport ou une réponse illisible, rien ne passe.
 */
public class CoreDelegationIntrospector implements Introspector {

    static final String PATH = "/api/v1/delegation/introspect";
    static final String DELEGATION_HEADER = "X-Qualitos-Delegation";

    private final String baseUrl;
    private final RestClient client;

    public CoreDelegationIntrospector(String baseUrl, RestClient client) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        this.client = client;
    }

    /** Ce qu'{@code api-core} rend, au format de son {@code DelegationViews.Introspection}. */
    record Reponse(boolean active, String reason, UUID tenantId, Delegation delegation) {
    }

    record Delegation(UUID sessionId, UUID tenantId, UUID accountId, String consultantName,
                      UUID firmId, String firmName, String kind, UUID engagementId,
                      DelegationScope scope, Instant expiresAt) {
    }

    @Override
    public Introspection introspect(String bearer, String token, boolean write) {
        if (baseUrl.isEmpty()) {
            throw new DelegationUnavailableException(
                    "qualitos.core.base-url n'est pas configuré : une session déléguée ne peut pas être vérifiée.");
        }
        Reponse r;
        try {
            r = client.get()
                    .uri(baseUrl + PATH + "?write=" + write)
                    .headers(h -> {
                        h.setBearerAuth(bearer);
                        h.set(DELEGATION_HEADER, token);
                    })
                    .retrieve()
                    .body(Reponse.class);
        } catch (RestClientException e) {
            throw new DelegationUnavailableException("api-core n'a pas pu vérifier la session déléguée.", e);
        }
        if (r == null) {
            throw new DelegationUnavailableException("api-core a rendu une réponse vide.");
        }
        if (!r.active() || r.delegation() == null) {
            return new Introspection(false, r.reason(), r.tenantId(), null);
        }
        Delegation d = r.delegation();
        if (d.sessionId() == null || d.tenantId() == null || d.accountId() == null || d.scope() == null) {
            throw new DelegationUnavailableException("api-core a rendu une session incomplète.");
        }
        return new Introspection(true, null, d.tenantId(), new DelegatedPrincipal(d.sessionId(),
                d.tenantId(), d.accountId(), d.consultantName(), d.firmId(), d.firmName(), d.kind(),
                d.engagementId(), d.scope(), d.expiresAt()));
    }
}
