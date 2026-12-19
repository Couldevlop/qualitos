package com.openlab.qualitos.quality.airouting.application;

import com.openlab.qualitos.quality.airouting.domain.AiProvider;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKey;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKeyRepository;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * La clé effective d'un client pour un fournisseur (ADR 0169) : la sienne s'il en
 * a saisi une, sinon celle de la plateforme, sinon aucune — l'ai-service retombe
 * alors sur sa variable d'environnement, comme avant.
 *
 * <p>Ne choisit jamais un fournisseur (ADR 0102) : il dit seulement avec quelle
 * clé répondrait chacun. Un chiffré illisible fait échouer l'appel : il ne se
 * replie ni sur la clé de la plateforme ni sur l'environnement, car le client
 * aurait alors été servi sous un compte qui n'est pas celui qu'il a choisi.
 */
public class AiProviderKeyResolver {

    private static final List<AiProvider> KEYED = Arrays.stream(AiProvider.values())
            .filter(p -> !p.isOnPremise())
            .toList();

    private final AiProviderKeyRepository repository;
    private final AiKeyCipher cipher;

    public AiProviderKeyResolver(AiProviderKeyRepository repository, AiKeyCipher cipher) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.cipher = Objects.requireNonNull(cipher, "cipher");
    }

    /**
     * Les clés à joindre à un appel LLM du client.
     *
     * @param pinned le fournisseur épinglé du client ; vide, l'ai-service choisira
     *               son défaut, et chaque fournisseur externe reçoit donc la clé
     *               qui serait la sienne
     * @return en clair, par fournisseur ; vide quand rien n'est en base
     */
    public Map<AiProvider, String> keysFor(UUID tenantId, Optional<AiProvider> pinned) {
        Objects.requireNonNull(tenantId, "tenantId");
        List<AiProvider> candidates = pinned.map(List::of).orElse(KEYED);
        Map<AiProvider, String> keys = new EnumMap<>(AiProvider.class);
        for (AiProvider provider : candidates) {
            if (provider.isOnPremise()) {
                continue;
            }
            effective(tenantId, provider).ifPresent(k -> keys.put(provider, cipher.decrypt(k.getCipherText())));
        }
        return keys;
    }

    /** Une clé en base servirait ce client pour ce fournisseur — sans rien déchiffrer. */
    public boolean hasKey(UUID tenantId, AiProvider provider) {
        return !provider.isOnPremise() && effective(tenantId, provider).isPresent();
    }

    private Optional<AiProviderKey> effective(UUID tenantId, AiProvider provider) {
        Optional<AiProviderKey> own = repository.findForTenant(tenantId, provider);
        return own.isPresent() ? own : repository.findPlatform(provider);
    }
}
