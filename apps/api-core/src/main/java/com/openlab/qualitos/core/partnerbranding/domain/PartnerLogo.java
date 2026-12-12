package com.openlab.qualitos.core.partnerbranding.domain;

import com.openlab.qualitos.core.tenant.LogoPolicy;
import com.openlab.qualitos.core.tenant.LogoRejectedException;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Set;

/**
 * Le logo d'un cabinet : les octets, leur type vérifié et leur empreinte.
 *
 * <p><b>La politique est celle du logo d'un client</b> ({@link LogoPolicy}) :
 * liste fermée de types, 512 Kio, et un contenu qui confirme le type annoncé.
 * Une seule règle de plus : <b>pas de WebP</b>. Le logo d'un client s'affiche
 * dans un navigateur ; celui d'un cabinet est fait pour être imprimé dans un
 * rapport PDF, et PDFBox n'y incruste pas le WebP sans une dépendance de plus.
 * L'accepter ici reviendrait à le perdre en silence au moment du rapport.
 */
public final class PartnerLogo {

    /** Les types qu'un rapport sait imprimer. */
    public static final Set<String> PRINTABLE = Set.of("image/png", "image/jpeg");

    private final String contentType;
    private final byte[] content;
    private final String sha256;

    private PartnerLogo(String contentType, byte[] content, String sha256) {
        this.contentType = contentType;
        this.content = content;
        this.sha256 = sha256;
    }

    /**
     * Vérifie un logo proposé.
     *
     * @throws PartnerBrandingRejectedException si le type, le poids ou le contenu ne passent pas
     */
    public static PartnerLogo upload(String declaredContentType, byte[] content) {
        String type;
        try {
            type = LogoPolicy.check(declaredContentType, content);
        } catch (LogoRejectedException e) {
            throw new PartnerBrandingRejectedException(reasonOf(e.getReason()), e.getMessage());
        }
        if (!PRINTABLE.contains(type)) {
            throw new PartnerBrandingRejectedException(PartnerBrandingRejectedException.Reason.TYPE,
                    "type de fichier refusé pour un rapport : " + type + " — attendus image/png, image/jpeg");
        }
        byte[] copie = content.clone();
        return new PartnerLogo(type, copie, sha256Of(copie));
    }

    /** Reconstitue un logo déjà vérifié, tel que le dépôt le relit. */
    public static PartnerLogo restore(String contentType, byte[] content, String sha256) {
        Objects.requireNonNull(contentType, "contentType");
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(sha256, "sha256");
        return new PartnerLogo(contentType, content.clone(), sha256);
    }

    public String contentType() {
        return contentType;
    }

    /** Une copie : le logo ne se modifie pas de l'extérieur. */
    public byte[] content() {
        return content.clone();
    }

    public int sizeBytes() {
        return content.length;
    }

    public String sha256() {
        return sha256;
    }

    private static PartnerBrandingRejectedException.Reason reasonOf(LogoRejectedException.Reason reason) {
        return switch (reason) {
            case TYPE -> PartnerBrandingRejectedException.Reason.TYPE;
            case SIZE -> PartnerBrandingRejectedException.Reason.SIZE;
            case CONTENT -> PartnerBrandingRejectedException.Reason.CONTENT;
        };
    }

    private static String sha256Of(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PartnerLogo other && contentType.equals(other.contentType)
                && sha256.equals(other.sha256) && Arrays.equals(content, other.content);
    }

    @Override
    public int hashCode() {
        return Objects.hash(contentType, sha256);
    }
}
