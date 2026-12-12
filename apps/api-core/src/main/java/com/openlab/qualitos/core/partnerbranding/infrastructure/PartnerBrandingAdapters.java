package com.openlab.qualitos.core.partnerbranding.infrastructure;

import com.openlab.qualitos.core.common.CurrentUser;
import com.openlab.qualitos.core.common.MissingTenantContextException;
import com.openlab.qualitos.core.delegation.application.DelegationService;
import com.openlab.qualitos.core.delegation.application.DelegationViews.ResolvedDelegation;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.core.delegation.domain.DelegationUnavailableException;
import com.openlab.qualitos.core.partner.FirmKind;
import com.openlab.qualitos.core.partner.PartnerFirmRepository;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ActorProvider;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.DelegatedReportResolver;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ReportBrandingRefusedException;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ReportBrandingUnavailableException;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.TenantProvider;
import com.openlab.qualitos.core.partnerbranding.domain.DelegatedReport;
import com.openlab.qualitos.core.partnerbranding.domain.FirmFacts;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerFirmDirectory;
import com.openlab.qualitos.core.security.TenantContext;

import java.util.Optional;
import java.util.UUID;

/** Les adaptateurs de contexte et de lecture de la marque des rapports. */
public final class PartnerBrandingAdapters {

    private PartnerBrandingAdapters() {
    }

    /** Les cabinets, lus dans le domaine partenaire qui les tient. */
    public static class FirmDirectory implements PartnerFirmDirectory {

        private final PartnerFirmRepository firms;

        public FirmDirectory(PartnerFirmRepository firms) {
            this.firms = firms;
        }

        @Override
        public Optional<FirmFacts> firm(UUID firmId) {
            return firms.findById(firmId).map(f -> new FirmFacts(f.getId(), f.getName(),
                    f.getKind() == FirmKind.PUBLISHER, f.isActive()));
        }
    }

    /**
     * La session déléguée, rejouée par le service de la délégation : signature,
     * échéance, titulaire, accord en vigueur (ADR 0158 §4). Une lecture : la
     * marque d'un rapport ne demande pas la portée en écriture.
     */
    public static class SessionResolver implements DelegatedReportResolver {

        private final DelegationService delegation;

        public SessionResolver(DelegationService delegation) {
            this.delegation = delegation;
        }

        @Override
        public DelegatedReport resolve(UUID bearerAccountId, String delegationToken) {
            ResolvedDelegation session;
            try {
                session = delegation.resolve(bearerAccountId, delegationToken, false);
            } catch (DelegationRefusedException e) {
                throw new ReportBrandingRefusedException(e.getMessage());
            } catch (DelegationUnavailableException e) {
                throw new ReportBrandingUnavailableException(e.getMessage());
            }
            return new DelegatedReport(session.tenantId(), session.engagementId(), session.firmId());
        }
    }

    /** Le client du jeton validé. */
    public static class JwtTenantProvider implements TenantProvider {

        @Override
        public UUID requireTenantId() {
            String raw = TenantContext.getTenantId();
            if (raw == null || raw.isBlank()) {
                throw new MissingTenantContextException();
            }
            return UUID.fromString(raw);
        }
    }

    /** La personne du jeton validé. */
    public static class JwtActorProvider implements ActorProvider {

        @Override
        public Optional<UUID> actorId() {
            return CurrentUser.userId();
        }
    }
}
