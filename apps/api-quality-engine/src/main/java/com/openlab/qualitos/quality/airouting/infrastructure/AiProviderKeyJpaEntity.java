package com.openlab.qualitos.quality.airouting.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Table {@code ai_provider_keys} (V201, ADR 0169) : une clé chiffrée par portée,
 * par client et par fournisseur. {@code tenant_id} est nul pour la plateforme, et
 * la base vérifie qu'il concorde avec {@code scope}.
 */
@Entity
@Table(name = "ai_provider_keys")
public class AiProviderKeyJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "scope", nullable = false, length = 10, updatable = false)
    private String scope;

    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;

    @Column(name = "provider", nullable = false, length = 20, updatable = false)
    private String provider;

    @Column(name = "key_cipher", nullable = false, length = 2048)
    private String keyCipher;

    @Column(name = "key_last4", nullable = false, length = 4)
    private String keyLast4;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getScope() { return scope; }
    public void setScope(String scope) { this.scope = scope; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getKeyCipher() { return keyCipher; }
    public void setKeyCipher(String keyCipher) { this.keyCipher = keyCipher; }
    public String getKeyLast4() { return keyLast4; }
    public void setKeyLast4(String keyLast4) { this.keyLast4 = keyLast4; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public UUID getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(UUID updatedBy) { this.updatedBy = updatedBy; }

    /** Ni le chiffré ni le reste de la clé, si une trace venait à imprimer l'entité. */
    @Override
    public String toString() {
        return "AiProviderKeyJpaEntity[" + scope + "," + tenantId + "," + provider + ",****" + keyLast4 + "]";
    }
}
