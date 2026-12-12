package com.openlab.qualitos.quality.blockchain.infrastructure;

import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.crypto.domain.model.SignatureEnvelope;
import com.openlab.qualitos.quality.blockchain.domain.AnchorReceiptSeal;
import com.openlab.qualitos.quality.blockchain.domain.BlockchainAnchorPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Ancrage Phase A (ADR 0012) : signe l'empreinte chaînée du reçu et le client
 * ({@link AnchorReceiptSeal}, ADR 0161) avec une enveloppe hybride
 * (Ed25519 + ML-DSA-65, ADR 0011) et persiste un <b>reçu chaîné append-only</b>.
 * Notarisation cryptographiquement vérifiable, sans réseau Fabric (Phase B).
 *
 * <p>Le {@code txRef} retourné est l'id du reçu — stocké sur chaque
 * {@code AuditEvent} du lot ({@code blockchainTxRef}) par {@code AnchoringService}.
 */
@Component
@Profile("!test")
public class SignedAnchorAdapter implements BlockchainAnchorPort {

    private static final Logger log = LoggerFactory.getLogger(SignedAnchorAdapter.class);

    /** Hash de genèse (premier reçu d'un tenant) — 64 zéros hex. */
    static final String GENESIS_HASH = AnchorReceiptSeal.GENESIS_HASH;

    /** Contexte de suite crypto pour les blocs d'ancrage (ADR 0011). */
    private static final String SIGN_CONTEXT = "blockchain-block";

    private final AnchorReceiptRepository receipts;
    private final HybridSignatureService signer;
    private final Clock clock;

    public SignedAnchorAdapter(AnchorReceiptRepository receipts,
                               HybridSignatureService signer,
                               Clock clock) {
        this.receipts = receipts;
        this.signer = signer;
        this.clock = clock;
    }

    @Override
    @Transactional
    public String submitRoot(UUID tenantId, String merkleRootHex) {
        AnchorReceiptEntity prev =
                receipts.findTopByTenantIdOrderBySeqNoDesc(tenantId).orElse(null);
        String prevHash = prev != null ? prev.getReceiptHash() : GENESIS_HASH;
        long seqNo = prev != null ? prev.getSeqNo() + 1 : 1L;

        // À la milliseconde : c'est la précision que l'empreinte enchaîne, et ce
        // que la base rend à la relecture doit la recalculer à l'identique.
        Instant signedAt = Instant.now(clock).truncatedTo(ChronoUnit.MILLIS);
        String receiptHash = AnchorReceiptSeal.receiptHash(merkleRootHex, prevHash, signedAt, seqNo);
        // La signature couvre le chaînage et le client, pas la seule racine (ADR 0161).
        SignatureEnvelope envelope =
                signer.sign(SIGN_CONTEXT, AnchorReceiptSeal.signedMessage(tenantId, receiptHash));

        AnchorReceiptEntity receipt = new AnchorReceiptEntity(
                UUID.randomUUID(), tenantId, seqNo, merkleRootHex, prevHash,
                receiptHash, envelope.encode(), signedAt, signedAt);
        receipts.save(receipt);

        log.info("[anchor] tenant={} seq={} root={} receipt={}",
                tenantId, seqNo, merkleRootHex, receipt.getId());
        return receipt.getId().toString();
    }
}
