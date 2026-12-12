package com.openlab.qualitos.quality.delegation.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Qui agit, chez qui, et à quel titre, pour une requête déléguée admise par
 * {@code api-core} (ADR 0158).
 *
 * <p>Les noms ont été figés à l'ouverture de la session : c'est eux que la
 * piste d'audit du client recopie, l'annuaire du client ne connaissant pas le
 * consultant.
 *
 * @param kind {@code PARTNER} pour un cabinet, {@code PUBLISHER} pour l'équipe de l'éditeur
 */
public record DelegatedPrincipal(
        UUID sessionId,
        UUID tenantId,
        UUID accountId,
        String consultantName,
        UUID firmId,
        String firmName,
        String kind,
        UUID engagementId,
        DelegationScope scope,
        Instant expiresAt) {

    /** La marque d'une session déléguée, ajoutée au rôle métier. */
    public static final String DELEGATED_AUTHORITY = "ROLE_DELEGATED_SESSION";

    public DelegatedPrincipal {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(scope, "scope");
    }

    /** Les seules autorités d'une requête déléguée : le rôle de la portée et la marque. */
    public List<String> authorities() {
        return List.of(scope.authority(), DELEGATED_AUTHORITY);
    }

    /** Vrai si la personne vient de l'équipe de l'éditeur plutôt que d'un cabinet. */
    public boolean publisherSupport() {
        return "PUBLISHER".equals(kind);
    }

    /**
     * « Jeanne Martin (Cabinet Alpha) » ou « Jeanne Martin (support de l'éditeur) ».
     * Ce que l'administrateur du client lit dans sa piste d'audit.
     */
    public String actorLabel() {
        String qui = consultantName == null || consultantName.isBlank() ? accountId.toString() : consultantName;
        String pour = publisherSupport() ? "support de l'éditeur"
                : (firmName == null || firmName.isBlank() ? "cabinet " + firmId : firmName);
        return qui + " (" + pour + ")";
    }
}
