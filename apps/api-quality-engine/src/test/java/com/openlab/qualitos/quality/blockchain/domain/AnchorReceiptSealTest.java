package com.openlab.qualitos.quality.blockchain.domain;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AnchorReceiptSealTest {

    static final String ROOT = "a".repeat(64);
    static final String PREV = AnchorReceiptSeal.GENESIS_HASH;
    static final Instant AT = Instant.parse("2026-12-12T10:00:00.123Z");
    static final UUID TENANT = UUID.fromString("0d6e7f80-91a2-4b3c-8d4e-5f6a7b8c9d0e");

    @Test
    void receiptHash_isSha256OfRootPrevMillisAndRank() {
        // Valeur attendue calculée hors du code testé : sha256 de la chaîne littérale.
        assertThat(AnchorReceiptSeal.receiptHash(ROOT, PREV, AT, 3L))
                .isEqualTo(MerkleTree.sha256(ROOT + "|" + PREV + "|1797069600123|3"));
    }

    @Test
    void receiptHash_ignoresSubMillisecondPrecision() {
        assertThat(AnchorReceiptSeal.receiptHash(ROOT, PREV, AT.plusNanos(456_789), 3L))
                .isEqualTo(AnchorReceiptSeal.receiptHash(ROOT, PREV, AT, 3L));
    }

    @Test
    void receiptHash_changesWithEachChainedField() {
        String base = AnchorReceiptSeal.receiptHash(ROOT, PREV, AT, 3L);
        assertThat(AnchorReceiptSeal.receiptHash("b".repeat(64), PREV, AT, 3L)).isNotEqualTo(base);
        assertThat(AnchorReceiptSeal.receiptHash(ROOT, "c".repeat(64), AT, 3L)).isNotEqualTo(base);
        assertThat(AnchorReceiptSeal.receiptHash(ROOT, PREV, AT.plusMillis(1), 3L)).isNotEqualTo(base);
        assertThat(AnchorReceiptSeal.receiptHash(ROOT, PREV, AT, 4L)).isNotEqualTo(base);
    }

    @Test
    void signedMessage_bindsFormatTenantAndReceiptHash() {
        assertThat(new String(AnchorReceiptSeal.signedMessage(TENANT, "d".repeat(64)), StandardCharsets.UTF_8))
                .isEqualTo("qualitos-recu-ancrage/2|0d6e7f80-91a2-4b3c-8d4e-5f6a7b8c9d0e|" + "d".repeat(64));
    }

    @Test
    void legacyMessage_isTheRootAlone() {
        assertThat(AnchorReceiptSeal.legacyMessage(ROOT)).isEqualTo(ROOT.getBytes(StandardCharsets.UTF_8));
    }
}
