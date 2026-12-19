package com.openlab.qualitos.quality.airouting.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Port de persistance des clés de fournisseur (ADR 0169).
 *
 * <p>Chaque méthode nomme sa portée : aucune ne lit « une clé » sans dire si c'est
 * celle de la plateforme ou celle d'un client désigné, si bien qu'un appelant ne
 * peut pas prendre l'une pour l'autre.
 */
public interface AiProviderKeyRepository {

    Optional<AiProviderKey> findPlatform(AiProvider provider);

    Optional<AiProviderKey> findForTenant(UUID tenantId, AiProvider provider);

    List<AiProviderKey> listPlatform();

    List<AiProviderKey> listForTenant(UUID tenantId);

    /** Insère ou remplace : une clé par portée, par client et par fournisseur. */
    AiProviderKey save(AiProviderKey key);

    void deletePlatform(AiProvider provider);

    void deleteForTenant(UUID tenantId, AiProvider provider);
}
