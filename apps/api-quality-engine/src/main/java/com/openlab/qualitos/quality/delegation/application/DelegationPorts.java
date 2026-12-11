package com.openlab.qualitos.quality.delegation.application;

import com.openlab.qualitos.quality.delegation.domain.DelegatedPrincipal;
import com.openlab.qualitos.quality.delegation.domain.DelegationUnavailableException;

import java.util.UUID;

/** Les ports sortants de la délégation côté moteur, réalisés en infrastructure. */
public final class DelegationPorts {

    private DelegationPorts() {
    }

    /**
     * La réponse d'{@code api-core} à une introspection.
     *
     * @param tenantId le client, y compris pour un refus, quand {@code api-core}
     *                 a vérifié la signature du jeton ; nul sinon
     */
    public record Introspection(boolean active, String reason, UUID tenantId, DelegatedPrincipal principal) {
    }

    /** Demande à {@code api-core} de revérifier une requête déléguée, sans cache. */
    public interface Introspector {

        /**
         * @param bearer le jeton Keycloak de la requête, propagé tel quel
         * @param token  le jeton de délégation de la requête, propagé tel quel
         * @throws DelegationUnavailableException si {@code api-core} ne répond pas
         */
        Introspection introspect(String bearer, String token, boolean write);
    }

    /** Écrit dans la piste d'audit chaînée du client (ADR 0158 §6). */
    public interface DelegationAudit {

        /** Une requête déléguée a été servie, avec son statut. */
        void served(DelegatedPrincipal principal, RequestFacts request, int status);

        /** Une requête déléguée a été refusée, chez ce client. */
        void refused(UUID tenantId, UUID accountId, DelegatedPrincipal principalOrNull,
                     RequestFacts request, String reason);
    }

    /** Ce qu'on retient d'une requête pour la piste : jamais son corps. */
    public record RequestFacts(String method, String path, String ipAddress, String userAgent) {
    }
}
