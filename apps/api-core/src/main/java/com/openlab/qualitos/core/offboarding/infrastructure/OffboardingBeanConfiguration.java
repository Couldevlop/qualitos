package com.openlab.qualitos.core.offboarding.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.core.identity.IdentityProvider;
import com.openlab.qualitos.core.platformaudit.PlatformAuditService;
import com.openlab.qualitos.core.tenant.TenantRepository;
import com.openlab.qualitos.core.tenant.TenantService;
import com.openlab.qualitos.core.offboarding.application.OffboardingService;
import com.openlab.qualitos.core.offboarding.domain.OffboardingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.time.Clock;
import java.util.List;

/** Assemble la fin de contrat côté api-core (ADR 0163). */
@Configuration
public class OffboardingBeanConfiguration {

    @Bean
    OffboardingRepository offboardingRepository(OffboardingJpaRepository repository, ObjectMapper json) {
        return new OffboardingRepositoryAdapter(repository, json);
    }

    @Bean
    OffboardingService offboardingService(
            OffboardingRepository repository,
            TenantRepository tenantRepository,
            TenantService tenantService,
            DataSource dataSource,
            IdentityProvider identity,
            PlatformAuditService platformAudit,
            RestClient.Builder builder,
            @Value("${qualitos.quality-engine.base-url:}") String engineUrl,
            @Value("${qualitos.iot-hub.base-url:}") String iotUrl,
            @Value("${qualitos.security.step-up.enforced:true}") boolean stepUpEnforced,
            @Value("${qualitos.security.step-up.accepted-acr:2,3,gold,mfa}") List<String> acceptedAcr,
            @Value("${qualitos.security.step-up.accepted-amr:otp,mfa,hwk,swk,face,fpt,iris}") List<String> acceptedAmr,
            Clock clock) {
        RestClient client = builder.build();
        IotHubClient iot = new IotHubClient(iotUrl, client);
        return new OffboardingService(repository,
                new TenantsAdapter(tenantRepository, tenantService),
                new SatellitePartAdapter(dataSource, iot),
                new QualityEngineOffboardingAdapter(engineUrl, client),
                iot,
                new IdentityAccounts(dataSource, identity),
                new JdbcCoreData(dataSource),
                new JwtSecondFactor(stepUpEnforced, acceptedAcr, acceptedAmr),
                new CurrentUserActor(),
                new PlatformJournalAdapter(platformAudit),
                new PdfBoxCertificateRenderer(),
                clock);
    }
}
