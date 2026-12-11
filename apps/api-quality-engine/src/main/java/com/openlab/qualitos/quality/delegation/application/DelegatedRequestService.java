package com.openlab.qualitos.quality.delegation.application;

import com.openlab.qualitos.quality.delegation.application.DelegationPorts.DelegationAudit;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.Introspection;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.Introspector;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.RequestFacts;
import com.openlab.qualitos.quality.delegation.domain.DelegatedPrincipal;
import com.openlab.qualitos.quality.delegation.domain.DelegatedRequestPolicy;
import com.openlab.qualitos.quality.delegation.domain.DelegationRefusedException;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Admettre une requête déléguée sur le moteur, puis la consigner (ADR 0158 §4-6).
 *
 * <p>Classe simple, sans annotation de cadre.
 *
 * <p><b>Rien n'est gardé d'une requête à l'autre.</b> Chaque requête redemande à
 * {@code api-core} si la session, l'accord et la portée tiennent encore : la
 * reprise par le client vaut pour la requête suivante.
 */
public class DelegatedRequestService {

    private final Introspector introspector;
    private final DelegationAudit audit;

    public DelegatedRequestService(Introspector introspector, DelegationAudit audit) {
        this.introspector = Objects.requireNonNull(introspector);
        this.audit = Objects.requireNonNull(audit);
    }

    /**
     * Admet la requête, ou lève {@link DelegationRefusedException} après avoir
     * consigné le refus chez le client quand on le connaît de façon sûre.
     *
     * @param bearerAccountId le {@code sub} du jeton Keycloak validé
     */
    public DelegatedPrincipal admit(UUID bearerAccountId, String bearer, String token, RequestFacts request) {
        boolean write = DelegatedRequestPolicy.isWrite(request.method());
        Introspection reponse = introspector.introspect(bearer, token, write);
        if (!reponse.active() || reponse.principal() == null) {
            String raison = reponse.reason() == null ? "Session déléguée refusée." : reponse.reason();
            if (reponse.tenantId() != null) {
                audit.refused(reponse.tenantId(), bearerAccountId, null, request, raison);
            }
            throw new DelegationRefusedException(raison);
        }
        DelegatedPrincipal principal = reponse.principal();
        if (!principal.accountId().equals(bearerAccountId)) {
            // api-core le vérifie déjà ; une réponse qui dirait le contraire est
            // une réponse à laquelle on ne se fie pas.
            audit.refused(principal.tenantId(), bearerAccountId, principal, request,
                    "Le jeton de délégation n'appartient pas au compte connecté.");
            throw new DelegationRefusedException("Le jeton de délégation n'appartient pas au compte connecté.");
        }
        Optional<String> refus = DelegatedRequestPolicy.refusal(principal.scope(), request.method(), request.path());
        if (refus.isPresent()) {
            audit.refused(principal.tenantId(), bearerAccountId, principal, request, refus.get());
            throw new DelegationRefusedException(refus.get());
        }
        return principal;
    }

    /** Consigne une requête servie, quel que soit son statut. */
    public void served(DelegatedPrincipal principal, RequestFacts request, int status) {
        audit.served(principal, request, status);
    }
}
