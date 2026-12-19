package com.openlab.qualitos.quality.airouting.application;

import com.openlab.qualitos.quality.airouting.domain.AiKeyScope;
import com.openlab.qualitos.quality.airouting.domain.AiProvider;

import java.util.UUID;

/**
 * Port d'audit (OWASP A09) des clés de fournisseur (ADR 0169) : qui a posé,
 * remplacé ou retiré quelle clé, et quand — jamais la clé elle-même, ni son chiffré.
 */
public interface AiProviderKeyAuditPublisher {

    /**
     * @param journalTenant le journal où l'acte s'inscrit : celui du client pour sa
     *                      clé, celui de l'acteur pour une clé de plateforme
     * @param tenantId      le client propriétaire de la clé, {@code null} pour la plateforme
     * @param lastFour      les quatre derniers caractères, pour reconnaître la clé
     * @param replaced      une clé existait déjà pour ce fournisseur et cette portée
     */
    void stored(UUID journalTenant, AiKeyScope scope, UUID tenantId, AiProvider provider,
                String lastFour, boolean replaced, UUID actor);

    void removed(UUID journalTenant, AiKeyScope scope, UUID tenantId, AiProvider provider,
                 String lastFour, UUID actor);
}
