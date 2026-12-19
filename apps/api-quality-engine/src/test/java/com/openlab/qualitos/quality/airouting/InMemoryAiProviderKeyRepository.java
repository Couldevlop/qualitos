package com.openlab.qualitos.quality.airouting;

import com.openlab.qualitos.quality.airouting.application.AiProviderKeyResolver;
import com.openlab.qualitos.quality.airouting.domain.AiKeyScope;
import com.openlab.qualitos.quality.airouting.domain.AiProvider;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKey;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKeyRepository;
import com.openlab.qualitos.quality.airouting.infrastructure.SecretCipherAiKeyCipher;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Dépôt de clés en mémoire, pour les tests qui n'ont pas besoin de la base. */
public class InMemoryAiProviderKeyRepository implements AiProviderKeyRepository {

    private final List<AiProviderKey> rows = new ArrayList<>();

    /** Aucune clé en base : la passerelle se comporte comme avant l'ADR 0169. */
    public static AiProviderKeyResolver noKeys() {
        return new AiProviderKeyResolver(new InMemoryAiProviderKeyRepository(), new SecretCipherAiKeyCipher(null));
    }

    @Override
    public Optional<AiProviderKey> findPlatform(AiProvider provider) {
        return rows.stream().filter(k -> k.getScope() == AiKeyScope.PLATFORM && k.getProvider() == provider)
                .findFirst();
    }

    @Override
    public Optional<AiProviderKey> findForTenant(UUID tenantId, AiProvider provider) {
        return rows.stream().filter(k -> k.getScope() == AiKeyScope.TENANT
                        && Objects.equals(k.getTenantId().orElse(null), tenantId) && k.getProvider() == provider)
                .findFirst();
    }

    @Override
    public List<AiProviderKey> listPlatform() {
        return rows.stream().filter(k -> k.getScope() == AiKeyScope.PLATFORM)
                .sorted(Comparator.comparing(k -> k.getProvider().wireName())).toList();
    }

    @Override
    public List<AiProviderKey> listForTenant(UUID tenantId) {
        return rows.stream().filter(k -> k.getScope() == AiKeyScope.TENANT
                        && Objects.equals(k.getTenantId().orElse(null), tenantId))
                .sorted(Comparator.comparing(k -> k.getProvider().wireName())).toList();
    }

    @Override
    public AiProviderKey save(AiProviderKey key) {
        rows.removeIf(k -> k.getScope() == key.getScope() && k.getProvider() == key.getProvider()
                && Objects.equals(k.getTenantId(), key.getTenantId()));
        rows.add(key);
        return key;
    }

    @Override
    public void deletePlatform(AiProvider provider) {
        rows.removeIf(k -> k.getScope() == AiKeyScope.PLATFORM && k.getProvider() == provider);
    }

    @Override
    public void deleteForTenant(UUID tenantId, AiProvider provider) {
        rows.removeIf(k -> k.getScope() == AiKeyScope.TENANT && k.getProvider() == provider
                && Objects.equals(k.getTenantId().orElse(null), tenantId));
    }

    public int size() {
        return rows.size();
    }
}
