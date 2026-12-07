package com.openlab.qualitos.quality.capa.recurrencemeasure.infrastructure;

import com.openlab.qualitos.quality.capa.recurrencemeasure.application.CapaRecurrenceLinkPort;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.EffectivenessAnswerPort;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.MeasureScopeProvider;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureService;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceTenantProvider;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.VerifiedCapaPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Le service d'application est une classe simple : son câblage est ici (§18.3). */
@Configuration
public class RecurrenceMeasureBeanConfiguration {

    @Bean
    public RecurrenceMeasureService recurrenceMeasureService(
            VerifiedCapaPort capas, CapaRecurrenceLinkPort links,
            EffectivenessAnswerPort answers, RecurrenceTenantProvider tenants,
            MeasureScopeProvider scopes) {
        return new RecurrenceMeasureService(capas, links, answers, tenants, scopes);
    }
}
