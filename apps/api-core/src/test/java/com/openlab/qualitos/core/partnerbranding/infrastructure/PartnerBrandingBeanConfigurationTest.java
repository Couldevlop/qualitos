package com.openlab.qualitos.core.partnerbranding.infrastructure;

import com.openlab.qualitos.core.delegation.application.DelegationService;
import com.openlab.qualitos.core.partner.PartnerEngagementRepository;
import com.openlab.qualitos.core.partner.PartnerFirmRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Le câblage produit des services complets, sans contexte Spring. */
class PartnerBrandingBeanConfigurationTest {

    @Test
    void les_deux_services_se_cablent() {
        PartnerBrandingBeanConfiguration config = new PartnerBrandingBeanConfiguration();
        assertThat(config.partnerBrandingService(mock(PartnerFirmBrandJpaRepository.class),
                mock(PartnerFirmRepository.class))).isNotNull();
        assertThat(config.reportCoBrandingService(mock(EngagementCoBrandingJpaRepository.class),
                mock(PartnerEngagementRepository.class), mock(PartnerFirmBrandJpaRepository.class),
                mock(PartnerFirmRepository.class), mock(DelegationService.class), Clock.systemUTC())).isNotNull();
    }
}
