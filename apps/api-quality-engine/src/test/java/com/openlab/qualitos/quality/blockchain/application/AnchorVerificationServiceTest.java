package com.openlab.qualitos.quality.blockchain.application;

import com.openlab.qualitos.crypto.application.CryptoSuiteConfig;
import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.crypto.domain.model.SignatureAlgorithm;
import com.openlab.qualitos.crypto.domain.port.SignatureProvider;
import com.openlab.qualitos.crypto.infrastructure.BouncyCastleSignatureProvider;
import com.openlab.qualitos.crypto.infrastructure.InMemorySigningKeyProvider;
import com.openlab.qualitos.quality.blockchain.domain.AnchorReadPort;
import com.openlab.qualitos.quality.blockchain.domain.AnchorReceiptSeal;
import com.openlab.qualitos.quality.blockchain.domain.AnchorVerificationResult;
import com.openlab.qualitos.quality.blockchain.domain.MerkleTree;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnchorVerificationServiceTest {

    @Mock AnchorReadPort read;

    static final UUID TENANT = UUID.randomUUID();
    static final String TX = UUID.randomUUID().toString();
    static final List<String> LEAVES = List.of("h1", "h2", "h3");
    static final String ROOT = MerkleTree.root(LEAVES);
    static final String PREV = AnchorReceiptSeal.GENESIS_HASH;
    static final Instant SIGNED_AT = Instant.parse("2026-12-12T10:00:00.123Z");
    static final long SEQ = 1L;
    static final String RECEIPT_HASH = AnchorReceiptSeal.receiptHash(ROOT, PREV, SIGNED_AT, SEQ);

    HybridSignatureService signer;
    AnchorVerificationService service;

    private static HybridSignatureService newSigner(String keyRef) {
        return new HybridSignatureService(
                new CryptoSuiteConfig(),
                List.<SignatureProvider>of(
                        new BouncyCastleSignatureProvider(SignatureAlgorithm.ED25519),
                        new BouncyCastleSignatureProvider(SignatureAlgorithm.ML_DSA_65)),
                new InMemorySigningKeyProvider(keyRef,
                        algo -> new BouncyCastleSignatureProvider(algo).generateKeyPair()),
                Clock.systemUTC());
    }

    /** Un reçu tel que SignedAnchorAdapter l'écrit : signature sur client + empreinte chaînée. */
    private static AnchorReadPort.ReceiptView receipt(HybridSignatureService s) {
        String sig = s.sign("blockchain-block", AnchorReceiptSeal.signedMessage(TENANT, RECEIPT_HASH)).encode();
        return new AnchorReadPort.ReceiptView(ROOT, PREV, RECEIPT_HASH, SIGNED_AT, SEQ, sig);
    }

    @BeforeEach
    void setup() {
        signer = newSigner("platform-v1");
        service = new AnchorVerificationService(read, signer);
    }

    private void stub(UUID tenant, AnchorReadPort.ReceiptView view, List<String> leaves) {
        when(read.txRefForEvent(tenant, "h2")).thenReturn(Optional.of(TX));
        when(read.receipt(tenant, TX)).thenReturn(Optional.of(view));
        when(read.integrityHashesForTxRef(tenant, TX)).thenReturn(leaves);
    }

    @Test
    void verify_returnsVerified_whenRootChainAndSignatureMatch() {
        stub(TENANT, receipt(signer), LEAVES);

        AnchorVerificationResult result = service.verify(TENANT, "h2");

        assertThat(result.status()).isEqualTo(AnchorVerificationResult.Status.VERIFIED);
        assertThat(result.txRef()).isEqualTo(TX);
        assertThat(result.merkleRoot()).isEqualTo(ROOT);
        assertThat(result.detail()).doesNotContain("antérieur");
    }

    @Test
    void verify_notAnchored_whenEventUnknown() {
        when(read.txRefForEvent(TENANT, "x")).thenReturn(Optional.empty());
        assertThat(service.verify(TENANT, "x").status())
                .isEqualTo(AnchorVerificationResult.Status.NOT_ANCHORED);
    }

    @Test
    void verify_notAnchored_whenReceiptMissing() {
        when(read.txRefForEvent(TENANT, "h2")).thenReturn(Optional.of(TX));
        when(read.receipt(TENANT, TX)).thenReturn(Optional.empty());
        assertThat(service.verify(TENANT, "h2").status())
                .isEqualTo(AnchorVerificationResult.Status.NOT_ANCHORED);
    }

    @Test
    void verify_tampered_whenEventAbsentFromBatch() {
        stub(TENANT, receipt(signer), List.of("h1", "h3")); // h2 retiré
        assertThat(service.verify(TENANT, "h2").status())
                .isEqualTo(AnchorVerificationResult.Status.TAMPERED);
    }

    @Test
    void verify_tampered_whenRecomputedRootDiffers() {
        stub(TENANT, receipt(signer), List.of("h2", "h9"));
        assertThat(service.verify(TENANT, "h2").status())
                .isEqualTo(AnchorVerificationResult.Status.TAMPERED);
    }

    @Test
    void verify_tampered_whenSignatureFromForeignKey() {
        // Reçu bien formé mais signé par une autre clé → épinglage échoue.
        stub(TENANT, receipt(newSigner("attacker-v1")), LEAVES);
        assertThat(service.verify(TENANT, "h2").status())
                .isEqualTo(AnchorVerificationResult.Status.TAMPERED);
    }

    @Test
    void verify_tampered_whenRankRewritten() {
        // Rang réécrit : l'empreinte stockée ne se recalcule plus.
        AnchorReadPort.ReceiptView r = receipt(signer);
        stub(TENANT, new AnchorReadPort.ReceiptView(
                r.merkleRoot(), r.prevReceiptHash(), r.receiptHash(), r.signedAt(), 2L, r.signature()), LEAVES);

        AnchorVerificationResult result = service.verify(TENANT, "h2");
        assertThat(result.status()).isEqualTo(AnchorVerificationResult.Status.TAMPERED);
        assertThat(result.detail()).contains("empreinte du reçu");
    }

    @Test
    void verify_tampered_whenChainRewrittenAndHashRecomputed() {
        // Chaînage réécrit ET empreinte recalculée en conséquence : la signature,
        // qui couvre l'empreinte, ne suit pas.
        String forgedPrev = "f".repeat(64);
        String forged = AnchorReceiptSeal.receiptHash(ROOT, forgedPrev, SIGNED_AT, SEQ);
        stub(TENANT, new AnchorReadPort.ReceiptView(
                ROOT, forgedPrev, forged, SIGNED_AT, SEQ, receipt(signer).signature()), LEAVES);

        AnchorVerificationResult result = service.verify(TENANT, "h2");
        assertThat(result.status()).isEqualTo(AnchorVerificationResult.Status.TAMPERED);
        assertThat(result.detail()).isEqualTo("signature du reçu invalide");
    }

    @Test
    void verify_tampered_whenReceiptPresentedForAnotherTenant() {
        // Le même reçu, lu comme celui d'un autre client : la signature lie le client.
        UUID other = UUID.randomUUID();
        stub(other, receipt(signer), LEAVES);
        assertThat(service.verify(other, "h2").status())
                .isEqualTo(AnchorVerificationResult.Status.TAMPERED);
    }

    @Test
    void verify_legacyReceipt_signedOverRootOnly_isVerifiedAndSaidSo() {
        String legacySig = signer.sign("blockchain-block", AnchorReceiptSeal.legacyMessage(ROOT)).encode();
        stub(TENANT, new AnchorReadPort.ReceiptView(ROOT, PREV, RECEIPT_HASH, SIGNED_AT, SEQ, legacySig), LEAVES);

        AnchorVerificationResult result = service.verify(TENANT, "h2");
        assertThat(result.status()).isEqualTo(AnchorVerificationResult.Status.VERIFIED);
        assertThat(result.detail()).contains("antérieur à l'ADR 0161");
    }

    @Test
    void verify_notAnchored_whenHashBlank() {
        assertThat(service.verify(TENANT, "  ").status())
                .isEqualTo(AnchorVerificationResult.Status.NOT_ANCHORED);
    }
}
