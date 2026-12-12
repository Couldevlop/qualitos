package com.openlab.qualitos.core.partnerbranding.application;

import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ActorProvider;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.DelegatedReportResolver;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.TenantProvider;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.CoBrandingView;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.ConsentView;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.ReportBrandingView;
import com.openlab.qualitos.core.partnerbranding.domain.CoBranding;
import com.openlab.qualitos.core.partnerbranding.domain.DelegatedReport;
import com.openlab.qualitos.core.partnerbranding.domain.EngagementCoBranding;
import com.openlab.qualitos.core.partnerbranding.domain.EngagementCoBrandingRepository;
import com.openlab.qualitos.core.partnerbranding.domain.FirmFacts;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrand;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandRepository;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandingNotFoundException;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerFirmDirectory;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Les deux côtés de la marque d'un cabinet sur les rapports d'un client
 * (ADR 0160) :
 *
 * <ul>
 *   <li>le <b>client</b> l'accepte ou la retire, accord par accord ;</li>
 *   <li>le <b>moteur</b>, au moment de produire un rapport en session déléguée,
 *       demande s'il porte une marque, et laquelle.</li>
 * </ul>
 *
 * <p>Le client vient toujours d'un jeton : celui du membre qui décide, ou la
 * session déléguée revérifiée. Jamais d'un paramètre.
 */
public class ReportCoBrandingService {

    private final EngagementCoBrandingRepository consents;
    private final PartnerFirmDirectory firms;
    private final PartnerBrandRepository brands;
    private final DelegatedReportResolver sessions;
    private final TenantProvider tenant;
    private final ActorProvider actor;
    private final Clock clock;

    public ReportCoBrandingService(EngagementCoBrandingRepository consents, PartnerFirmDirectory firms,
                                   PartnerBrandRepository brands, DelegatedReportResolver sessions,
                                   TenantProvider tenant, ActorProvider actor, Clock clock) {
        this.consents = consents;
        this.firms = firms;
        this.brands = brands;
        this.sessions = sessions;
        this.tenant = tenant;
        this.actor = actor;
        this.clock = clock;
    }

    /** Les accords du client courant, chacun avec ce qu'il a décidé. */
    public List<ConsentView> consents() {
        return consents.ofTenant(tenant.requireTenantId()).stream().map(ConsentView::of).toList();
    }

    /** Le client courant accepte ou retire la marque du cabinet sur un de ses accords. */
    public ConsentView decide(UUID engagementId, boolean allow) {
        UUID client = tenant.requireTenantId();
        EngagementCoBranding decision = (engagementId == null ? null : consents.find(engagementId).orElse(null));
        if (decision == null) {
            throw new PartnerBrandingNotFoundException("Accord introuvable.");
        }
        decision.decide(client, allow, actor.actorId().orElse(null), Instant.now(clock));
        consents.save(decision);
        return ConsentView.of(decision);
    }

    /**
     * La marque que doit porter un rapport produit dans cette session déléguée.
     * « Aucune » est une réponse, pas une erreur.
     */
    public ReportBrandingView forDelegatedReport(UUID bearerAccountId, String delegationToken) {
        DelegatedReport report = sessions.resolve(bearerAccountId, delegationToken);
        EngagementCoBranding consent = consents.find(report.engagementId()).orElse(null);
        FirmFacts firm = firms.firm(report.firmId()).orElse(null);
        PartnerBrand brand = brands.findByFirm(report.firmId()).orElse(null);
        return new ReportBrandingView(CoBranding.decide(report, consent, firm, brand)
                .map(CoBrandingView::of)
                .orElse(null));
    }
}
