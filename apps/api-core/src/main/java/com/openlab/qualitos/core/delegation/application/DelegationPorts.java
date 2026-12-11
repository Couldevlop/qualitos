package com.openlab.qualitos.core.delegation.application;

import com.openlab.qualitos.core.delegation.domain.AccessGrant;
import com.openlab.qualitos.core.delegation.domain.DelegatedSession;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.core.delegation.domain.DelegationScope;
import com.openlab.qualitos.core.delegation.domain.DelegationUnavailableException;

import java.time.Instant;
import java.util.UUID;

/**
 * Les ports sortants de la délégation, déclarés par celui qui s'en sert
 * ({@code CLAUDE.md} §18.3 règle 3) et réalisés en infrastructure.
 */
public final class DelegationPorts {

    private DelegationPorts() {
    }

    /**
     * L'accès d'un cabinet chez un client, tel que le domaine partenaire le
     * décide (ADR 0106). La délégation ne réécrit pas cette règle : elle la
     * consulte.
     */
    public interface PartnerAccess {

        /**
         * L'accès ouvert à ce compte par cet accord, aujourd'hui.
         *
         * @throws DelegationRefusedException si l'accord n'est pas celui du cabinet
         *         du compte, ou s'il n'ouvre rien ce jour
         */
        AccessGrant grantFor(UUID accountId, UUID engagementId);

        /**
         * Rejoue les trois conditions vivantes de l'ADR 0106 pour ce compte chez
         * ce client, et la portée si la requête écrit.
         *
         * @return l'identifiant de l'accord en vigueur
         * @throws DelegationRefusedException si l'une tombe
         */
        UUID recheck(UUID accountId, UUID tenantId, boolean write);
    }

    /** Ce que porte un jeton de délégation dont la signature a été vérifiée. */
    public record DelegationClaims(UUID sessionId, UUID accountId, UUID tenantId,
                                   DelegationScope scope, Instant expiresAt) {
    }

    /** Émet et vérifie les jetons de délégation. */
    public interface DelegationTokens {

        /** @throws DelegationUnavailableException si la clé de signature manque */
        String issue(DelegatedSession session);

        /**
         * @throws DelegationRefusedException     si le jeton est illisible, falsifié ou échu
         * @throws DelegationUnavailableException si la clé de signature manque
         */
        DelegationClaims verify(String token);
    }

    /** Consigne l'ouverture et la fin des sessions dans la piste de la plateforme. */
    public interface DelegationAudit {

        void opened(DelegatedSession session);

        void closed(DelegatedSession session);

        void revoked(DelegatedSession session);
    }
}
