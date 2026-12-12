package com.openlab.qualitos.core.partnerbranding.infrastructure;

import com.openlab.qualitos.core.delegation.application.DelegationService;
import com.openlab.qualitos.core.partner.PartnerEngagementRepository;
import com.openlab.qualitos.core.partner.PartnerFirmRepository;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingService;
import com.openlab.qualitos.core.partnerbranding.application.ReportCoBrandingService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Câblage Spring de la marque des cabinets sur les rapports (ADR 0160). */
@Configuration
public class PartnerBrandingBeanConfiguration {

    @Bean
    public PartnerBrandingService partnerBrandingService(PartnerFirmBrandJpaRepository brands,
                                                         PartnerFirmRepository firms) {
        return new PartnerBrandingService(new PartnerBrandRepositoryAdapter(brands),
                new PartnerBrandingAdapters.FirmDirectory(firms));
    }

    @Bean
    public ReportCoBrandingService reportCoBrandingService(EngagementCoBrandingJpaRepository decisions,
                                                           PartnerEngagementRepository engagements,
                                                           PartnerFirmBrandJpaRepository brands,
                                                           PartnerFirmRepository firms,
                                                           DelegationService delegation,
                                                           Clock clock) {
        return new ReportCoBrandingService(
                new EngagementCoBrandingRepositoryAdapter(engagements, decisions),
                new PartnerBrandingAdapters.FirmDirectory(firms),
                new PartnerBrandRepositoryAdapter(brands),
                new PartnerBrandingAdapters.SessionResolver(delegation),
                new PartnerBrandingAdapters.JwtTenantProvider(),
                new PartnerBrandingAdapters.JwtActorProvider(),
                clock);
    }
}
