package com.openlab.qualitos.quality.procedure.application;

import java.util.UUID;

/**
 * Sceller l'empreinte d'une procédure approuvée : signature hybride (Ed25519 +
 * ML-DSA) puis ancrage, par les ports communs de la plateforme (§18.2 #5).
 *
 * <p>Le message signé lie l'empreinte à ce qu'elle approuve :
 * {@code procedure:{tenantId}:{procedureId}:{version}:{sha256}} en UTF-8, sous le
 * contexte de suite {@code procedure}. Une signature ne se rejoue donc ni sur une
 * autre procédure, ni sur une autre version, ni chez un autre client — la GED la
 * revérifie sous ce même format. Seule l'empreinte SHA-256 du contenu approuvé part
 * sur la chaîne, jamais le contenu ni le nom des signataires.
 */
public interface ProcedureSealPort {

    /**
     * @throws RuntimeException si la signature ou l'ancrage échoue : l'approbation
     *                          échoue alors aussi
     */
    Seal seal(UUID tenantId, UUID procedureId, String version, String sha256Hex);

    record Seal(String signature, String anchorTxRef) {
    }
}
