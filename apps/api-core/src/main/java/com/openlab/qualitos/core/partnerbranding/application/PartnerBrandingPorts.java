package com.openlab.qualitos.core.partnerbranding.application;

import com.openlab.qualitos.core.partnerbranding.domain.DelegatedReport;

import java.util.Optional;
import java.util.UUID;

/** Les ports de contexte de la marque des rapports, déclarés par qui s'en sert. */
public final class PartnerBrandingPorts {

    private PartnerBrandingPorts() {
    }

    /** Le client du jeton (§18.2 #2), jamais celui du corps ni du chemin. */
    public interface TenantProvider {
        UUID requireTenantId();
    }

    /** La personne qui agit, pour signer une décision. */
    public interface ActorProvider {
        Optional<UUID> actorId();
    }

    /**
     * Rejoue une session déléguée et rend ce qu'elle autorise : chez qui, sous
     * quel accord, pour quel cabinet (ADR 0158 §4).
     */
    public interface DelegatedReportResolver {

        /**
         * @param bearerAccountId le compte du jeton Keycloak de la requête
         * @param delegationToken le jeton de délégation de la même requête
         * @throws ReportBrandingRefusedException    si la session n'ouvre plus rien
         * @throws ReportBrandingUnavailableException si la délégation n'est pas disponible
         */
        DelegatedReport resolve(UUID bearerAccountId, String delegationToken);
    }

    /** La session ne vaut plus : la marque n'est pas due, la requête est refusée. */
    public static class ReportBrandingRefusedException extends RuntimeException {
        public ReportBrandingRefusedException(String message) {
            super(message);
        }
    }

    /** La délégation n'est pas en état de répondre (clé absente, par exemple). */
    public static class ReportBrandingUnavailableException extends RuntimeException {
        public ReportBrandingUnavailableException(String message) {
            super(message);
        }
    }
}
