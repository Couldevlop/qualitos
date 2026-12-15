package com.openlab.qualitos.quality.offboarding.domain;

import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Ce que l'export d'un client a produit : l'archive déposée, son empreinte, et
 * le nombre de lignes exportées par table du moteur.
 *
 * @param archiveKey     la clé de l'archive dans le stockage objet
 * @param archiveSha256  l'empreinte SHA-256 de l'archive entière
 * @param sizeBytes      sa taille
 * @param fileCount      le nombre de fichiers listés au manifeste
 * @param manifestSha256 l'empreinte du manifeste signé
 */
public record ExportReceipt(String archiveKey, String archiveSha256, long sizeBytes, int fileCount,
                            String manifestSha256, Map<String, Long> rowCounts) {

    public ExportReceipt {
        Objects.requireNonNull(archiveKey, "archiveKey");
        Objects.requireNonNull(archiveSha256, "archiveSha256");
        Objects.requireNonNull(manifestSha256, "manifestSha256");
        rowCounts = java.util.Collections.unmodifiableMap(new TreeMap<>(Objects.requireNonNull(rowCounts, "rowCounts")));
    }
}
