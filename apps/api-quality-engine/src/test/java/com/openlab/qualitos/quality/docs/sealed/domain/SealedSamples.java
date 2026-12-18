package com.openlab.qualitos.quality.docs.sealed.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Une approbation scellée cohérente, et un vérificateur qui ne croit que la bonne signature. */
public final class SealedSamples {

    public static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    public static final UUID PROCEDURE = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    public static final UUID AUTHOR = UUID.fromString("00000000-0000-0000-0000-0000000000c3");
    public static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-0000000000d4");
    public static final Instant T1 = Instant.parse("2026-12-10T09:00:00Z");
    public static final Instant T2 = Instant.parse("2026-12-11T10:00:00Z");
    public static final String CONTENT = "{\"t\":\"Maîtrise des non-conformités\",\"s\":[]}";
    public static final String HASH = SealedApproval.sha256(CONTENT);
    public static final String GOOD_SIGNATURE = "enveloppe-valide";

    private SealedSamples() {
    }

    /** Vrai seulement pour la bonne signature sur le message attendu du client TENANT. */
    public static SealVerifier verifier() {
        byte[] expected = approval().signedMessage(TENANT);
        return (message, signature) -> GOOD_SIGNATURE.equals(signature)
                && java.util.Arrays.equals(expected, message);
    }

    public static SealedApproval approval() {
        return approval(HASH, CONTENT, GOOD_SIGNATURE, "tx-42", signatories(HASH));
    }

    public static SealedApproval approval(String hash, String content, String signature, String anchor,
                                          List<SealedSignatory> signatories) {
        return new SealedApproval(SealSource.PROCEDURE, PROCEDURE, "1.0", hash, content, signature, anchor,
                signatories);
    }

    public static List<SealedSignatory> signatories(String hash) {
        return List.of(new SealedSignatory(AUTHOR, "Claire Martin", "Responsable qualité", T1, hash),
                new SealedSignatory(OTHER, "Paul Pilote", "Directeur", T2, hash));
    }

    public static SealedGedVersion version(boolean procedure, boolean archived, boolean draft, boolean file,
                                           boolean sealed) {
        return new SealedGedVersion(TENANT, UUID.randomUUID(), UUID.randomUUID(), 2, procedure, archived, draft,
                file, sealed);
    }

    public static SealedGedVersion acceptable() {
        return version(true, false, true, true, false);
    }
}
