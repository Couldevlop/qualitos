package com.openlab.qualitos.core.partnerbranding.infrastructure;

import com.openlab.qualitos.core.partner.PartnerEngagement;
import com.openlab.qualitos.core.partner.PartnerEngagementRepository;
import com.openlab.qualitos.core.partnerbranding.domain.EngagementCoBranding;
import com.openlab.qualitos.core.partnerbranding.domain.EngagementCoBrandingRepository;
import com.openlab.qualitos.core.partnerbranding.domain.EngagementState;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Le consentement d'un client, lu avec l'accord qu'il complète.
 *
 * <p>L'accord vient du domaine partenaire, qui le tient ; la décision, de la
 * table {@code partner_engagement_cobrandings}. Un accord sans ligne est rendu
 * indécis — donc non.
 */
public class EngagementCoBrandingRepositoryAdapter implements EngagementCoBrandingRepository {

    private final PartnerEngagementRepository engagements;
    private final EngagementCoBrandingJpaRepository decisions;

    public EngagementCoBrandingRepositoryAdapter(PartnerEngagementRepository engagements,
                                                 EngagementCoBrandingJpaRepository decisions) {
        this.engagements = engagements;
        this.decisions = decisions;
    }

    @Override
    public Optional<EngagementCoBranding> find(UUID engagementId) {
        return engagements.findById(engagementId)
                .map(e -> toDomain(e, decisions.findById(engagementId).orElse(null)));
    }

    @Override
    public List<EngagementCoBranding> ofTenant(UUID tenantId) {
        Map<UUID, EngagementCoBrandingJpaEntity> parAccord = decisions.findByTenantId(tenantId).stream()
                .collect(Collectors.toMap(EngagementCoBrandingJpaEntity::getEngagementId, Function.identity()));
        return engagements.findByTenantIdOrderByProposedAtDesc(tenantId).stream()
                .map(e -> toDomain(e, parAccord.get(e.getId())))
                .toList();
    }

    @Override
    public void save(EngagementCoBranding decision) {
        EngagementCoBrandingJpaEntity row = decisions.findById(decision.engagementId()).orElseGet(() -> {
            EngagementCoBrandingJpaEntity neuve = new EngagementCoBrandingJpaEntity();
            neuve.setEngagementId(decision.engagementId());
            neuve.setTenantId(decision.tenantId());
            return neuve;
        });
        row.setAllowed(decision.allowed());
        row.setDecidedBy(decision.decidedBy());
        row.setDecidedAt(decision.decidedAt());
        decisions.save(row);
    }

    private static EngagementCoBranding toDomain(PartnerEngagement e, EngagementCoBrandingJpaEntity row) {
        EngagementState etat = EngagementState.valueOf(e.getStatus().name());
        if (row == null) {
            return EngagementCoBranding.undecided(e.getId(), e.getTenantId(), e.getFirmId(), etat);
        }
        return new EngagementCoBranding(e.getId(), e.getTenantId(), e.getFirmId(), etat,
                row.isAllowed(), row.getDecidedBy(), row.getDecidedAt());
    }
}
