package com.openlab.qualitos.quality.storyboard.infrastructure;

import com.openlab.qualitos.quality.storyboard.application.StoryboardPrefillService;
import com.openlab.qualitos.quality.storyboard.application.TenantProvider;
import com.openlab.qualitos.quality.storyboard.domain.KpiReadings;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StoryboardPrefillBeanConfiguration {

    @Bean
    public StoryboardPrefillService storyboardPrefillService(
            KpiReadings kpis,
            @Qualifier("storyboardTenantContextProvider") TenantProvider tenants) {
        return new StoryboardPrefillService(kpis, tenants);
    }
}
