package com.openlab.qualitos.core.delegation.infrastructure;

import com.openlab.qualitos.core.delegation.application.DelegationPorts.PartnerAccess;
import com.openlab.qualitos.core.delegation.domain.AccessGrant;
import com.openlab.qualitos.core.delegation.domain.DelegateKind;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.core.delegation.domain.DelegationScope;
import com.openlab.qualitos.core.partner.FirmKind;
import com.openlab.qualitos.core.partner.PartnerAccessService;
import com.openlab.qualitos.core.partner.PartnerConsultant;
import com.openlab.qualitos.core.partner.PartnerConsultantRepository;
import com.openlab.qualitos.core.partner.PartnerEngagement;
import com.openlab.qualitos.core.partner.PartnerEngagementRepository;
import com.openlab.qualitos.core.partner.PartnerExceptions;
import com.openlab.qualitos.core.partner.PartnerFirm;
import com.openlab.qualitos.core.partner.PartnerFirmRepository;
import com.openlab.qualitos.core.tenant.Tenant;
import com.openlab.qualitos.core.tenant.TenantRepository;

import java.util.UUID;

/**
 * La délégation consulte le domaine partenaire, elle ne réécrit pas sa règle.
 *
 * <p>Les deux méthodes passent par {@link PartnerAccessService#requireAccess},
 * seul point par lequel l'ADR 0106 veut qu'un accès de cabinet passe : cabinet
 * actif, consultant actif, accord accordé et en vigueur ce jour, et portée.
 */
public class PartnerAccessAdapter implements PartnerAccess {

    /** Même réponse que l'accord existe ailleurs ou n'existe pas : rien à apprendre ici. */
    private static final String AUCUN_ACCES = "Aucun accès ouvert à votre cabinet sur cet accord.";

    private final PartnerAccessService partnerAccess;
    private final PartnerEngagementRepository engagements;
    private final PartnerConsultantRepository consultants;
    private final PartnerFirmRepository firms;
    private final TenantRepository tenants;

    public PartnerAccessAdapter(PartnerAccessService partnerAccess,
                                PartnerEngagementRepository engagements,
                                PartnerConsultantRepository consultants,
                                PartnerFirmRepository firms,
                                TenantRepository tenants) {
        this.partnerAccess = partnerAccess;
        this.engagements = engagements;
        this.consultants = consultants;
        this.firms = firms;
        this.tenants = tenants;
    }

    @Override
    public AccessGrant grantFor(UUID accountId, UUID engagementId) {
        PartnerEngagement demande = engagementId == null ? null
                : engagements.findById(engagementId).orElse(null);
        if (demande == null) {
            throw new DelegationRefusedException(AUCUN_ACCES);
        }
        PartnerEngagement enVigueur = require(accountId, demande.getTenantId(), false);
        if (!enVigueur.getId().equals(engagementId)) {
            // Un accord d'un autre cabinet chez le même client : le consultant n'y a pas droit.
            throw new DelegationRefusedException(AUCUN_ACCES);
        }
        PartnerConsultant fiche = consultants.findByAccountId(accountId)
                .orElseThrow(() -> new DelegationRefusedException(AUCUN_ACCES));
        PartnerFirm cabinet = firms.findById(enVigueur.getFirmId())
                .orElseThrow(() -> new DelegationRefusedException(AUCUN_ACCES));
        String client = tenants.findById(enVigueur.getTenantId()).map(Tenant::getName).orElse(null);
        return new AccessGrant(enVigueur.getId(), enVigueur.getTenantId(), client,
                cabinet.getId(), cabinet.getName(), kindOf(cabinet.getKind()),
                fiche.getId(), accountId, fiche.getDisplayName(),
                DelegationScope.valueOf(enVigueur.getScope().name()), enVigueur.getEndsOn());
    }

    @Override
    public UUID recheck(UUID accountId, UUID tenantId, boolean write) {
        return require(accountId, tenantId, write).getId();
    }

    private PartnerEngagement require(UUID accountId, UUID tenantId, boolean write) {
        try {
            return partnerAccess.requireAccess(accountId, tenantId, write);
        } catch (PartnerExceptions.AccessNotGranted e) {
            throw new DelegationRefusedException(e.getMessage());
        }
    }

    private static DelegateKind kindOf(FirmKind kind) {
        return kind == FirmKind.PUBLISHER ? DelegateKind.PUBLISHER : DelegateKind.PARTNER;
    }
}
