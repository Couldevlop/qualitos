package com.openlab.qualitos.quality.docs.sealed.application;

import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRecord;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * La preuve d'une approbation scellée, telle que la GED la montre : les
 * signataires, l'empreinte et la référence d'ancrage. Ni le contenu canonique ni
 * l'enveloppe de signature ne sortent : ils restent en base, pour la vérification.
 */
public record SealedApprovalView(UUID versionId, int versionNumber, String source, UUID sourceId,
                                 String sourceVersion, String sealedHash, String anchorTxRef, Instant acceptedAt,
                                 List<Signatory> signatories) {

    public record Signatory(String displayName, String function, Instant signedAt) {
    }

    static SealedApprovalView of(SealedApprovalRecord r) {
        return new SealedApprovalView(r.versionId(), r.versionNumber(), r.approval().source().prefix(),
                r.approval().sourceId(), r.approval().sourceVersion(), r.approval().sealedHash(),
                r.approval().anchorTxRef(), r.acceptedAt(),
                r.approval().signatories().stream()
                        .map(s -> new Signatory(s.displayName(), s.function(), s.signedAt()))
                        .toList());
    }
}
