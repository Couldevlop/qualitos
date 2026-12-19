package com.openlab.qualitos.quality.airouting.infrastructure;

import com.openlab.qualitos.quality.airouting.domain.AiKeyScope;
import com.openlab.qualitos.quality.airouting.domain.AiProvider;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKey;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKeyRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Adaptateur JPA du port {@link AiProviderKeyRepository} (ADR 0169). */
public class AiProviderKeyRepositoryAdapter implements AiProviderKeyRepository {

    private final AiProviderKeyJpaRepository jpa;

    public AiProviderKeyRepositoryAdapter(AiProviderKeyJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<AiProviderKey> findPlatform(AiProvider provider) {
        return jpa.findPlatform(provider.wireName()).map(AiProviderKeyRepositoryAdapter::toDomain);
    }

    @Override
    public Optional<AiProviderKey> findForTenant(UUID tenantId, AiProvider provider) {
        return jpa.findForTenant(tenantId, provider.wireName()).map(AiProviderKeyRepositoryAdapter::toDomain);
    }

    @Override
    public List<AiProviderKey> listPlatform() {
        return jpa.listPlatform().stream().map(AiProviderKeyRepositoryAdapter::toDomain).toList();
    }

    @Override
    public List<AiProviderKey> listForTenant(UUID tenantId) {
        return jpa.listForTenant(tenantId).stream().map(AiProviderKeyRepositoryAdapter::toDomain).toList();
    }

    /** Remplace la ligne de même portée, client et fournisseur ; en crée une sinon. */
    @Override
    public AiProviderKey save(AiProviderKey key) {
        String provider = key.getProvider().wireName();
        Optional<AiProviderKeyJpaEntity> existing = key.getScope() == AiKeyScope.PLATFORM
                ? jpa.findPlatform(provider)
                : jpa.findForTenant(key.getTenantId().orElseThrow(), provider);
        AiProviderKeyJpaEntity e = existing.orElseGet(() -> {
            AiProviderKeyJpaEntity fresh = new AiProviderKeyJpaEntity();
            fresh.setId(UUID.randomUUID());
            fresh.setScope(key.getScope().name());
            fresh.setTenantId(key.getTenantId().orElse(null));
            fresh.setProvider(provider);
            return fresh;
        });
        e.setKeyCipher(key.getCipherText());
        e.setKeyLast4(key.getLastFour());
        e.setUpdatedAt(key.getUpdatedAt());
        e.setUpdatedBy(key.getUpdatedBy());
        return toDomain(jpa.save(e));
    }

    @Override
    public void deletePlatform(AiProvider provider) {
        jpa.deletePlatform(provider.wireName());
    }

    @Override
    public void deleteForTenant(UUID tenantId, AiProvider provider) {
        jpa.deleteForTenant(tenantId, provider.wireName());
    }

    static AiProviderKey toDomain(AiProviderKeyJpaEntity e) {
        return new AiProviderKey(AiKeyScope.valueOf(e.getScope()), e.getTenantId(),
                AiProvider.parse(e.getProvider()), e.getKeyCipher(), e.getKeyLast4(),
                e.getUpdatedAt(), e.getUpdatedBy());
    }
}
