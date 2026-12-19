package com.openlab.qualitos.quality.airouting.infrastructure;

import com.openlab.qualitos.quality.airouting.application.AiKeyCipher;
import com.openlab.qualitos.quality.airouting.application.AiPolicyAdminService;
import com.openlab.qualitos.quality.airouting.application.AiProviderKeyAdminService;
import com.openlab.qualitos.quality.airouting.application.AiProviderKeyResolver;
import com.openlab.qualitos.quality.airouting.application.TenantAiPolicyResolver;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKeyRepository;
import com.openlab.qualitos.quality.airouting.domain.TenantAiPolicyRepository;
import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Câblage du routage IA par tenant (ADR 0102) et des clés de fournisseur saisies
 * dans les consoles (ADR 0169). Les classes d'application restent des POJO,
 * testables sans Spring.
 *
 * <p>Le {@code Clock} vient de {@code CommonBeansConfiguration}, unique et
 * {@code @Primary}.
 */
@Configuration
public class AiRoutingBeanConfiguration {

    private static final Logger log = LoggerFactory.getLogger(AiRoutingBeanConfiguration.class);

    @Bean
    public TenantAiPolicyRepository tenantAiPolicyRepository(TenantAiPolicyJpaRepository jpa) {
        return new TenantAiPolicyRepositoryAdapter(jpa);
    }

    @Bean
    public TenantAiPolicyResolver tenantAiPolicyResolver(TenantAiPolicyRepository repository) {
        return new TenantAiPolicyResolver(repository);
    }

    @Bean
    public AiProviderKeyRepository aiProviderKeyRepository(AiProviderKeyJpaRepository jpa) {
        return new AiProviderKeyRepositoryAdapter(jpa);
    }

    /**
     * Sans clé maître, l'application DÉMARRE et le coffre REFUSE : aucune clé ne
     * s'enregistre, et les appels continuent avec l'environnement de l'ai-service.
     */
    @Bean
    public AiKeyCipher aiKeyCipher(@Value("${qualitos.ai.provider-keys.secret-key:}") String masterKey) {
        SecretCipherAiKeyCipher cipher = new SecretCipherAiKeyCipher(masterKey);
        if (!cipher.available()) {
            log.warn("ai.provider-keys.vault.absent : QUALITOS_AI_KEYS_SECRET_KEY absente ou trop courte. "
                    + "Les clés de fournisseur saisies en console seront REFUSÉES (jamais stockées en clair).");
        }
        return cipher;
    }

    @Bean
    public AiProviderKeyResolver aiProviderKeyResolver(AiProviderKeyRepository repository, AiKeyCipher cipher) {
        return new AiProviderKeyResolver(repository, cipher);
    }

    @Bean
    public AiProviderKeyAdminService aiProviderKeyAdminService(AiProviderKeyRepository repository,
                                                               AiKeyCipher cipher,
                                                               AuditEventService auditEvents,
                                                               Clock clock) {
        return new AiProviderKeyAdminService(repository, cipher, new JwtAiRoutingContext(),
                new AuditLogAiProviderKeyPublisher(auditEvents), clock);
    }

    @Bean
    public AiPolicyAdminService aiPolicyAdminService(TenantAiPolicyRepository repository,
                                                     AiGatewayClient gateway,
                                                     AuditEventService auditEvents,
                                                     Clock clock,
                                                     AiProviderKeyResolver keys) {
        return new AiPolicyAdminService(repository, new AiGatewayProviderCatalog(gateway),
                new JwtAiRoutingContext(), new AuditLogAiPolicyPublisher(auditEvents), clock, keys);
    }
}
