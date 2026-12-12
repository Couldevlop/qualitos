package com.openlab.qualitos.quality.delegation.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.delegation.application.DelegatedRequestService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Câblage Spring de la session déléguée côté moteur (ADR 0158).
 *
 * <p>Le client HTTP vers {@code api-core} est BORNÉ comme les autres clients
 * sortants du moteur : chaque requête déléguée l'attend, et un {@code api-core}
 * muet ne doit pas retenir le fil jusqu'au 504 de la passerelle.
 */
@Configuration
public class DelegationBeanConfiguration {

    @Bean
    public DelegatedRequestService delegatedRequestService(
            @Value("${qualitos.core.base-url:}") String coreBaseUrl,
            @Value("${qualitos.core.connect-timeout-ms:5000}") int connectTimeoutMs,
            @Value("${qualitos.core.read-timeout-ms:10000}") int readTimeoutMs,
            RestClient.Builder builder,
            AuditEventService auditEvents,
            ObjectMapper objectMapper) {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(connectTimeoutMs);
        rf.setReadTimeout(readTimeoutMs);
        return new DelegatedRequestService(
                new CoreDelegationIntrospector(coreBaseUrl, builder.requestFactory(rf).build()),
                new AuditLogDelegationAudit(auditEvents, objectMapper));
    }
}
