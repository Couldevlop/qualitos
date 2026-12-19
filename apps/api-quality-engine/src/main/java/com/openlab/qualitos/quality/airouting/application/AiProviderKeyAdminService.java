package com.openlab.qualitos.quality.airouting.application;

import com.openlab.qualitos.quality.airouting.domain.AiApiKey;
import com.openlab.qualitos.quality.airouting.domain.AiKeyScope;
import com.openlab.qualitos.quality.airouting.domain.AiProvider;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKey;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKeyRepository;
import com.openlab.qualitos.quality.airouting.domain.KeylessAiProviderException;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Saisie des clés de fournisseur d'IA depuis les consoles (ADR 0169).
 *
 * <p>Deux portées, deux séries de méthodes, jamais mêlées :
 * <ul>
 *   <li><b>plateforme</b> — appelée depuis la seule surface du super-administrateur ;</li>
 *   <li><b>client</b> — le client est celui du JETON, jamais un paramètre (§18.2 n° 2) :
 *       un administrateur ne lit ni n'écrit la clé d'un autre client.</li>
 * </ul>
 *
 * <p>La clé saisie est chiffrée avant d'atteindre le dépôt, et aucune vue ne la
 * rend. Chaque pose, remplacement et retrait est journalisé, sans la valeur. Le
 * second facteur est exigé par la couche web, avant d'arriver ici.
 */
public class AiProviderKeyAdminService {

    private static final List<AiProvider> KEYED = Arrays.stream(AiProvider.values())
            .filter(p -> !p.isOnPremise())
            .toList();

    private final AiProviderKeyRepository repository;
    private final AiKeyCipher cipher;
    private final AiRoutingContext context;
    private final AiProviderKeyAuditPublisher audit;
    private final Clock clock;

    public AiProviderKeyAdminService(AiProviderKeyRepository repository, AiKeyCipher cipher,
                                     AiRoutingContext context, AiProviderKeyAuditPublisher audit, Clock clock) {
        this.repository = repository;
        this.cipher = cipher;
        this.context = context;
        this.audit = audit;
        this.clock = clock;
    }

    // ---- plateforme ------------------------------------------------------------

    public AiProviderKeyDto.Listing listPlatform() {
        return listing(AiKeyScope.PLATFORM, repository.listPlatform());
    }

    public AiProviderKeyDto.Listing setPlatform(AiProviderKeyDto.SetCommand command) {
        UUID journal = context.requireTenantId();
        UUID actor = context.requireActorId();
        AiProvider provider = keyed(command.provider());
        AiApiKey key = AiApiKey.of(command.apiKey());
        boolean replaced = repository.findPlatform(provider).isPresent();
        repository.save(AiProviderKey.platform(provider, cipher.encrypt(key.reveal()), key.lastFour(),
                Instant.now(clock), actor));
        audit.stored(journal, AiKeyScope.PLATFORM, null, provider, key.lastFour(), replaced, actor);
        return listPlatform();
    }

    /** Sans clé enregistrée, ne fait rien : retirer deux fois n'est pas une erreur. */
    public AiProviderKeyDto.Listing removePlatform(String rawProvider) {
        UUID journal = context.requireTenantId();
        UUID actor = context.requireActorId();
        AiProvider provider = keyed(rawProvider);
        repository.findPlatform(provider).ifPresent(existing -> {
            repository.deletePlatform(provider);
            audit.removed(journal, AiKeyScope.PLATFORM, null, provider, existing.getLastFour(), actor);
        });
        return listPlatform();
    }

    // ---- client du jeton -------------------------------------------------------

    public AiProviderKeyDto.Listing listTenant() {
        UUID tenant = context.requireTenantId();
        return listing(AiKeyScope.TENANT, repository.listForTenant(tenant));
    }

    public AiProviderKeyDto.Listing setTenant(AiProviderKeyDto.SetCommand command) {
        UUID tenant = context.requireTenantId();
        UUID actor = context.requireActorId();
        AiProvider provider = keyed(command.provider());
        AiApiKey key = AiApiKey.of(command.apiKey());
        boolean replaced = repository.findForTenant(tenant, provider).isPresent();
        repository.save(AiProviderKey.forTenant(tenant, provider, cipher.encrypt(key.reveal()), key.lastFour(),
                Instant.now(clock), actor));
        audit.stored(tenant, AiKeyScope.TENANT, tenant, provider, key.lastFour(), replaced, actor);
        return listTenant();
    }

    /** Sans clé enregistrée, ne fait rien. Le client retombe sur la clé de la plateforme. */
    public AiProviderKeyDto.Listing removeTenant(String rawProvider) {
        UUID tenant = context.requireTenantId();
        UUID actor = context.requireActorId();
        AiProvider provider = keyed(rawProvider);
        repository.findForTenant(tenant, provider).ifPresent(existing -> {
            repository.deleteForTenant(tenant, provider);
            audit.removed(tenant, AiKeyScope.TENANT, tenant, provider, existing.getLastFour(), actor);
        });
        return listTenant();
    }

    // ---------------------------------------------------------------------------

    private static AiProvider keyed(String raw) {
        AiProvider provider = AiProvider.parse(raw);
        if (provider.isOnPremise()) {
            throw new KeylessAiProviderException(provider);
        }
        return provider;
    }

    private AiProviderKeyDto.Listing listing(AiKeyScope scope, List<AiProviderKey> stored) {
        Map<AiProvider, AiProviderKey> byProvider = stored.stream()
                .collect(Collectors.toMap(AiProviderKey::getProvider, Function.identity(), (a, b) -> a));
        List<AiProviderKeyDto.KeyView> views = KEYED.stream()
                .map(p -> Optional.ofNullable(byProvider.get(p))
                        .map(k -> new AiProviderKeyDto.KeyView(p.wireName(), true, k.getLastFour(),
                                k.getUpdatedAt(), k.getUpdatedBy()))
                        .orElseGet(() -> new AiProviderKeyDto.KeyView(p.wireName(), false, null, null, null)))
                .toList();
        return new AiProviderKeyDto.Listing(scope.name(), cipher.available(), views);
    }
}
