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
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.List;

/** Assemble la fin de contrat côté api-core (ADR 0163). */
@Configuration
public class OffboardingBeanConfiguration {

    /**
     * Délai de lecture des appels au moteur et au hub IoT. L'ingress de la fin
     * de contrat coupe à 90 s (templates/ingress-offboarding.yaml) : un appel
     * qui s'arrête à 75 s laisse à api-core le temps d'enregistrer l'échec et
     * de répondre avant que le proxy ne coupe.
     */
    static final Duration READ_TIMEOUT = Duration.ofSeconds(75);
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    static JdkClientHttpRequestFactory requestFactory() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        factory.setReadTimeout(READ_TIMEOUT);
        return factory;
    }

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
        RestClient client = builder.clone().requestFactory(requestFactory()).build();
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
