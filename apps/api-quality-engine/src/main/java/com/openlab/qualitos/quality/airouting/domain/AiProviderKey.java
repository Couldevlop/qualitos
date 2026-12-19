package com.openlab.qualitos.quality.airouting.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * La clé d'un fournisseur d'IA externe, chiffrée, pour la plateforme ou pour un
 * client (ADR 0169).
 *
 * <p>L'agrégat ne porte jamais la clé en clair : seulement son chiffré et ses
 * quatre derniers caractères. Ses invariants — un fournisseur qui utilise une clé,
 * une portée qui concorde avec le client — sont ici, pour qu'aucun appelant ne
 * puisse écrire une ligne qui les contourne.
 *
 * <p>Domaine pur : aucune dépendance Spring ni JPA.
 */
public final class AiProviderKey {

    private final AiKeyScope scope;
    private final UUID tenantId;
    private final AiProvider provider;
    private final String cipherText;
    private final String lastFour;
    private final Instant updatedAt;
    private final UUID updatedBy;

    public AiProviderKey(AiKeyScope scope, UUID tenantId, AiProvider provider, String cipherText,
                         String lastFour, Instant updatedAt, UUID updatedBy) {
        this.scope = Objects.requireNonNull(scope, "scope");
        this.provider = Objects.requireNonNull(provider, "provider");
        if (provider.isOnPremise()) {
            throw new KeylessAiProviderException(provider);
        }
        if (scope == AiKeyScope.PLATFORM && tenantId != null) {
            throw new IllegalArgumentException("une clé de plateforme n'appartient à aucun client");
        }
        if (scope == AiKeyScope.TENANT && tenantId == null) {
            throw new IllegalArgumentException("une clé de client désigne son client");
        }
        if (cipherText == null || cipherText.isBlank()) {
            throw new IllegalArgumentException("cipherText");
        }
        if (lastFour == null || lastFour.length() != 4) {
            throw new IllegalArgumentException("lastFour");
        }
        this.tenantId = tenantId;
        this.cipherText = cipherText;
        this.lastFour = lastFour;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        this.updatedBy = Objects.requireNonNull(updatedBy, "updatedBy");
    }

    /** La clé de la plateforme pour ce fournisseur. */
    public static AiProviderKey platform(AiProvider provider, String cipherText, String lastFour,
                                         Instant at, UUID by) {
        return new AiProviderKey(AiKeyScope.PLATFORM, null, provider, cipherText, lastFour, at, by);
    }

    /** La clé propre d'un client pour ce fournisseur. */
    public static AiProviderKey forTenant(UUID tenantId, AiProvider provider, String cipherText,
                                          String lastFour, Instant at, UUID by) {
        return new AiProviderKey(AiKeyScope.TENANT, Objects.requireNonNull(tenantId, "tenantId"),
                provider, cipherText, lastFour, at, by);
    }

    public AiKeyScope getScope() { return scope; }
    public Optional<UUID> getTenantId() { return Optional.ofNullable(tenantId); }
    public AiProvider getProvider() { return provider; }
    public String getCipherText() { return cipherText; }
    public String getLastFour() { return lastFour; }
    public Instant getUpdatedAt() { return updatedAt; }
    public UUID getUpdatedBy() { return updatedBy; }

    /** Ni le chiffré ni la clé : de quoi tracer, rien de quoi rejouer. */
    @Override
    public String toString() {
        return "AiProviderKey[" + scope + "," + (tenantId == null ? "-" : tenantId) + ","
                + provider.wireName() + ",****" + lastFour + "]";
    }
}
