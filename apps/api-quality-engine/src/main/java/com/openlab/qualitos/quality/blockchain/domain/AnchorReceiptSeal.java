package com.openlab.qualitos.quality.blockchain.domain;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * Ce que scelle un reçu d'ancrage (ADR 0012, ADR 0161).
 *
 * <p>L'empreinte d'un reçu enchaîne sa racine de Merkle, l'empreinte du reçu
 * précédent, sa date (en millisecondes) et son rang. La signature porte sur
 * cette empreinte ET sur le client : réécrire le chaînage, la date, le rang,
 * ou présenter le reçu comme celui d'un autre client invalide la signature.
 *
 * <p>Les reçus antérieurs à l'ADR 0161 ne signaient que la racine
 * ({@link #legacyMessage}) : leur chaînage n'est couvert que par l'empreinte
 * recalculée, pas par la signature.
 */
public final class AnchorReceiptSeal {

    /** Empreinte de genèse : le « précédent » du premier reçu d'un client. */
    public static final String GENESIS_HASH = "0".repeat(64);

    /** Préfixe du message signé : il distingue ce format de tout autre usage de la clé. */
    public static final String FORMAT = "qualitos-recu-ancrage/2";

    private AnchorReceiptSeal() {}

    /** Empreinte du reçu : {@code sha256(racine|précédent|millisecondes|rang)}. */
    public static String receiptHash(String merkleRoot, String prevReceiptHash, Instant signedAt, long seqNo) {
        return MerkleTree.sha256(merkleRoot + "|" + prevReceiptHash + "|" + signedAt.toEpochMilli() + "|" + seqNo);
    }

    /** Message signé : {@code qualitos-recu-ancrage/2|client|empreinte du reçu}. */
    public static byte[] signedMessage(UUID tenantId, String receiptHash) {
        return (FORMAT + "|" + tenantId + "|" + receiptHash).getBytes(StandardCharsets.UTF_8);
    }

    /** Message des reçus antérieurs à l'ADR 0161 : la racine seule. */
    public static byte[] legacyMessage(String merkleRoot) {
        return merkleRoot.getBytes(StandardCharsets.UTF_8);
    }
}
