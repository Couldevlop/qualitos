package com.openlab.qualitos.quality.procedure.application;

import java.util.UUID;

/**
 * Sceller l'empreinte d'une procédure approuvée : signature hybride (Ed25519 +
 * ML-DSA) puis ancrage, par les ports communs de la plateforme (§18.2 #5).
 *
 * <p>Seule l'empreinte part sur la chaîne, jamais le contenu ni le nom des
 * signataires.
 */
public interface ProcedureSealPort {

    /**
     * @throws RuntimeException si la signature ou l'ancrage échoue : l'approbation
     *                          échoue alors aussi
     */
    Seal seal(UUID tenantId, String sha256Hex);

    record Seal(String signature, String anchorTxRef) {
    }
}
