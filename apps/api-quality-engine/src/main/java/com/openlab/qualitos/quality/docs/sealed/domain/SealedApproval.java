package com.openlab.qualitos.quality.docs.sealed.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Une approbation recueillie, signée et ancrée HORS de la GED, présentée à la GED
 * pour qu'elle l'accepte telle quelle (ADR 0168).
 *
 * <p>Elle porte le contenu approuvé sous sa forme canonique, son empreinte SHA-256,
 * la signature hybride de la plateforme, la référence d'ancrage et les signataires.
 * La GED ne croit rien sur parole : {@link #verify} recalcule l'empreinte sur le
 * contenu, vérifie la signature sur le message que la GED reconstruit elle-même
 * (client, source, version, empreinte), exige l'ancrage et des signatures toutes
 * posées sur cette empreinte.
 */
public final class SealedApproval {

    static final int MAX_ANCHOR = 200;
    private static final Pattern SHA256_HEX = Pattern.compile("[0-9a-f]{64}");

    private final SealSource source;
    private final UUID sourceId;
    private final String sourceVersion;
    private final String sealedHash;
    private final String sealedContent;
    private final String sealSignature;
    private final String anchorTxRef;
    private final List<SealedSignatory> signatories;

    public SealedApproval(SealSource source, UUID sourceId, String sourceVersion, String sealedHash,
                          String sealedContent, String sealSignature, String anchorTxRef,
                          List<SealedSignatory> signatories) {
        if (source == null || sourceId == null || sourceVersion == null || sourceVersion.isBlank()) {
            throw new SealedApprovalRefusedException("L'approbation scellée ne dit pas d'où elle vient.");
        }
        this.source = source;
        this.sourceId = sourceId;
        this.sourceVersion = sourceVersion.strip();
        this.sealedHash = sealedHash;
        this.sealedContent = sealedContent;
        this.sealSignature = sealSignature;
        this.anchorTxRef = anchorTxRef;
        this.signatories = signatories == null ? List.of() : List.copyOf(signatories);
    }

    /**
     * Le message que la source a signé, reconstruit par la GED : la signature d'une
     * approbation est liée au client, à la source, à sa version et à l'empreinte.
     */
    public byte[] signedMessage(UUID tenantId) {
        return (source.prefix() + ":" + tenantId + ":" + sourceId + ":" + sourceVersion + ":" + sealedHash)
                .getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Le contrôle du sceau, entier, avant toute écriture.
     *
     * @throws SealedApprovalRefusedException au premier point invérifiable
     */
    public void verify(UUID tenantId, SealVerifier verifier) {
        if (tenantId == null) {
            throw new SealedApprovalRefusedException("Client inconnu : le sceau ne peut pas être vérifié.");
        }
        if (sealedHash == null || !SHA256_HEX.matcher(sealedHash).matches()) {
            throw new SealedApprovalRefusedException("L'empreinte scellée n'est pas une empreinte SHA-256.");
        }
        if (sealedContent == null || !sealedHash.equals(sha256(sealedContent))) {
            throw new SealedApprovalRefusedException("L'empreinte scellée ne correspond pas au contenu approuvé.");
        }
        if (anchorTxRef == null || anchorTxRef.isBlank() || anchorTxRef.length() > MAX_ANCHOR) {
            throw new SealedApprovalRefusedException("L'approbation n'est pas ancrée : référence d'ancrage absente.");
        }
        if (signatories.isEmpty()) {
            throw new SealedApprovalRefusedException("L'approbation scellée n'a aucun signataire.");
        }
        if (signatories.stream().anyMatch(s -> !sealedHash.equals(s.signedHash()))) {
            throw new SealedApprovalRefusedException("Une signature ne porte pas sur l'empreinte scellée.");
        }
        if (sealSignature == null || sealSignature.isBlank()
                || !verifier.verifies(signedMessage(tenantId), sealSignature)) {
            throw new SealedApprovalRefusedException("La signature hybride du sceau ne se vérifie pas.");
        }
    }

    /** La dernière signature : celle qui a approuvé. */
    public SealedSignatory lastSignatory() {
        return signatories.stream().max(Comparator.comparing(SealedSignatory::signedAt))
                .orElseThrow(() -> new SealedApprovalRefusedException("L'approbation scellée n'a aucun signataire."));
    }

    public Instant approvedAt() {
        return lastSignatory().signedAt();
    }

    static String sha256(String content) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    public SealSource source() { return source; }
    public UUID sourceId() { return sourceId; }
    public String sourceVersion() { return sourceVersion; }
    public String sealedHash() { return sealedHash; }
    public String sealedContent() { return sealedContent; }
    public String sealSignature() { return sealSignature; }
    public String anchorTxRef() { return anchorTxRef; }
    public List<SealedSignatory> signatories() { return signatories; }
}
