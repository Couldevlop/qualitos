package com.openlab.qualitos.quality.standards.evidenceupload.domain;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Un fichier déposé comme preuve depuis l'espace d'une norme, tel qu'il entrera dans
 * la GED.
 *
 * <p>Le fichier n'est pas stocké ici : il devient un document de la GED, par ses
 * services, avec ses contrôles (type admis, signature binaire, taille, quota,
 * déduplication par empreinte — ADR 0094). Ce qui se décide ici, c'est ce que la GED
 * ne peut pas deviner :
 * <ul>
 *   <li>le <b>code</b> du document, unique chez le client : « PRV- », la date et l'heure
 *       du dépôt en UTC, et six caractères tirés au hasard, pour que deux dépôts de la
 *       même seconde ne se heurtent pas ;</li>
 *   <li>son <b>titre</b> : le nom du fichier sans son extension, tel que la personne l'a
 *       nommé ;</li>
 *   <li>s'il s'agit d'une <b>image</b> : l'analyse par l'IA lit le texte d'un document,
 *       et une image n'en a pas — l'écran le dit au lieu de promettre une suggestion.</li>
 * </ul>
 */
public final class EvidenceDeposit {

    /** La longueur de la colonne {@code documents.title} (V7). */
    static final int MAX_TITLE = 255;
    static final String CODE_PREFIX = "PRV-";

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT).withZone(ZoneOffset.UTC);
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "gif", "bmp", "tif",
            "tiff", "heic");

    private final String code;
    private final String title;
    private final String fileName;
    private final String contentType;
    private final byte[] content;

    @SuppressWarnings("java:S2384")
    private EvidenceDeposit(String code, String title, String fileName, String contentType, byte[] content) {
        this.code = code;
        this.title = title;
        this.fileName = fileName;
        this.contentType = contentType;
        this.content = content;
    }

    /**
     * @param salt tiré au hasard par l'appelant : le domaine ne lit pas d'aléa en statique
     */
    public static EvidenceDeposit of(String fileName, String contentType, byte[] content, Instant now, UUID salt) {
        if (content == null || content.length == 0) {
            throw new EvidenceFileRejectedException("Empty file");
        }
        if (fileName == null || fileName.isBlank()) {
            throw new EvidenceFileRejectedException("A file name is required");
        }
        if (now == null || salt == null) {
            throw new IllegalArgumentException("Un dépôt est daté et distingué");
        }
        String name = baseName(fileName.strip()).strip();
        if (name.isEmpty()) {
            throw new EvidenceFileRejectedException("A file name is required");
        }
        String code = CODE_PREFIX + STAMP.format(now) + "-"
                + salt.toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
        return new EvidenceDeposit(code, titleOf(name), name, contentType, content);
    }

    /** Le nom du fichier, sans le chemin qu'un navigateur ancien aurait pu joindre. */
    static String baseName(String fileName) {
        int slash = Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\'));
        return slash < 0 ? fileName : fileName.substring(slash + 1);
    }

    static String titleOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String title = (dot > 0 ? fileName.substring(0, dot) : fileName).replaceAll("\\s+", " ").strip();
        return title.length() <= MAX_TITLE ? title : title.substring(0, MAX_TITLE);
    }

    /** Une image : son type le dit, ou à défaut son extension. */
    public boolean isImage() {
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            return true;
        }
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 && IMAGE_EXTENSIONS.contains(fileName.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    public String code() { return code; }
    public String title() { return title; }
    public String fileName() { return fileName; }
    public String contentType() { return contentType; }
    /** Le contenu tel que reçu : jusqu'à 50 Mo, il n'est pas recopié à chaque lecture. */
    @SuppressWarnings("java:S2384")
    public byte[] content() { return content; }
}
