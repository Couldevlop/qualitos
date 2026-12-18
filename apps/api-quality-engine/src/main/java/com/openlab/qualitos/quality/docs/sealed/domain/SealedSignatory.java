package com.openlab.qualitos.quality.docs.sealed.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Un signataire de l'approbation scellée : qui a signé, en quelle fonction, quand,
 * et sur quelle empreinte. Le nom est celui figé à la signature.
 */
public record SealedSignatory(UUID accountId, String displayName, String function, Instant signedAt,
                              String signedHash) {

    public SealedSignatory {
        if (displayName == null || displayName.isBlank()) {
            throw new SealedApprovalRefusedException("Un signataire de l'approbation scellée n'a pas de nom.");
        }
        if (signedAt == null) {
            throw new SealedApprovalRefusedException("Un signataire de l'approbation scellée n'a pas de date de signature.");
        }
        displayName = displayName.strip();
        function = function == null ? "" : function.strip();
    }
}
