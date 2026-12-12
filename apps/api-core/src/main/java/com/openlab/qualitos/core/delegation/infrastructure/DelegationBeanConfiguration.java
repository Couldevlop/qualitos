package com.openlab.qualitos.core.delegation.infrastructure;

import com.openlab.qualitos.core.delegation.application.DelegationService;
import com.openlab.qualitos.core.partner.PartnerAccessService;
import com.openlab.qualitos.core.partner.PartnerConsultantRepository;
import com.openlab.qualitos.core.partner.PartnerEngagementRepository;
import com.openlab.qualitos.core.partner.PartnerFirmRepository;
import com.openlab.qualitos.core.platformaudit.PlatformAuditService;
import com.openlab.qualitos.core.secret.SecretProperties;
import com.openlab.qualitos.core.tenant.TenantRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.UUID;

/** Câblage Spring de la session déléguée (ADR 0158). */
@Configuration
public class DelegationBeanConfiguration {

    @Bean
    public DelegationService delegationService(DelegatedSessionJpaRepository sessions,
                                               PartnerAccessService partnerAccess,
                                               PartnerEngagementRepository engagements,
                                               PartnerConsultantRepository consultants,
                                               PartnerFirmRepository firms,
                                               TenantRepository tenants,
                                               PlatformAuditService platformAudit,
                                               SecretProperties secretProperties,
                                               Clock clock) {
        return new DelegationService(
                new DelegatedSessionRepositoryAdapter(sessions),
                new PartnerAccessAdapter(partnerAccess, engagements, consultants, firms, tenants),
                new HmacDelegationTokenAdapter(secretProperties::cleDechiffree, clock),
                new PlatformAuditDelegationAdapter(platformAudit),
                clock,
                UUID::randomUUID);
    }
}
