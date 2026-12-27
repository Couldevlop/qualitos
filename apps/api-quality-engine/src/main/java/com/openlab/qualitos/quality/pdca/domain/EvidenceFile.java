package com.openlab.qualitos.quality.pdca.domain;

import java.util.Map;

/**
 * Les contrôles d'entrée d'un fichier présenté en preuve, et ce qu'on en retient.
 *
 * <p>L'extension vient du type validé, jamais du nom fourni par le client
 * (OWASP). Les formats bureautiques sont admis par choix d'exploitation : un
 * classeur reste modifiable après coup, contrairement à un PDF ou une image.
 */
public record EvidenceFile(String contentType, String extension, String originalFilename) {

    /** Plafond par pièce — double rempart avec la limite multipart de Spring. */
    public static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;

    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "application/pdf", "pdf",
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp",
            "image/heic", "heic",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx");

    public static EvidenceFile accept(String contentType, String originalFilename, byte[] content) {
        if (content == null || content.length == 0) {
            throw new PdcaStepEvidenceValidationException("Empty evidence upload");
        }
        if (content.length > MAX_SIZE_BYTES) {
            throw new PdcaStepEvidenceTooLargeException(content.length, MAX_SIZE_BYTES);
        }
        String normalizedType = contentType == null ? "" : contentType.toLowerCase().trim();
        String extension = ALLOWED_TYPES.get(normalizedType);
        if (extension == null) {
            throw new PdcaStepEvidenceValidationException("Unsupported content type: " + contentType
                    + " (allowed: " + ALLOWED_TYPES.keySet() + ")");
        }
        // Le content-type déclaré est falsifiable : la signature binaire doit
        // correspondre au type annoncé, sinon un exécutable renommé passerait.
        if (!magicBytesMatch(normalizedType, content)) {
            throw new PdcaStepEvidenceValidationException(
                    "File content does not match the declared type '" + normalizedType + "'");
        }
        return new EvidenceFile(normalizedType, extension, sanitizeFilename(originalFilename));
    }

    /**
     * Vérifie que les premiers octets correspondent au type déclaré. docx et xlsx
     * sont des archives ZIP : la signature ne les distingue pas, elle écarte ce
     * qui n'est pas une archive et le type déclaré fait le reste.
     */
    static boolean magicBytesMatch(String normalizedType, byte[] c) {
        return switch (normalizedType) {
            case "application/pdf" -> startsWith(c, 0x25, 0x50, 0x44, 0x46, 0x2D); // %PDF-
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                 "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ->
                    startsWith(c, 0x50, 0x4B, 0x03, 0x04); // PK..
            case "image/jpeg" -> startsWith(c, 0xFF, 0xD8, 0xFF);
            case "image/png" -> startsWith(c, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A);
            case "image/webp" -> c.length >= 12
                    && startsWith(c, 0x52, 0x49, 0x46, 0x46)
                    && c[8] == 'W' && c[9] == 'E' && c[10] == 'B' && c[11] == 'P';
            case "image/heic" -> c.length >= 8
                    && c[4] == 'f' && c[5] == 't' && c[6] == 'y' && c[7] == 'p';
            default -> false; // type hors liste blanche : déjà refusé en amont
        };
    }

    private static boolean startsWith(byte[] c, int... prefix) {
        if (c.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if ((c[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /** Nom d'origine conservé à titre informatif, neutralisé, jamais réinjecté dans la clé. */
    private static String sanitizeFilename(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._-]", "_");
        return base.length() > 255 ? base.substring(0, 255) : base;
    }
}
