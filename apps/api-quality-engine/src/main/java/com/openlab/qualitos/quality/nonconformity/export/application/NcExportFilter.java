package com.openlab.qualitos.quality.nonconformity.export.application;

import com.openlab.qualitos.quality.nonconformity.NcCategory;
import com.openlab.qualitos.quality.nonconformity.NcOrigin;
import com.openlab.qualitos.quality.nonconformity.NcSeverity;
import com.openlab.qualitos.quality.nonconformity.NcStatus;

import java.util.List;
import java.util.UUID;

/**
 * Ce que l'écran montrait au moment où l'on a cliqué « Extraire ».
 *
 * <p>LES MÊMES FILTRES QUE LA LISTE, et c'est une exigence, pas un confort :
 * un bouton posé au-dessus d'une liste filtrée sur « réclamations majeures
 * ouvertes » doit extraire celles-là. Extraire tout le registre rendrait un
 * fichier qui ne correspond à rien de ce qui est à l'écran, et le destinataire
 * n'aurait aucun moyen de s'en apercevoir.
 *
 * <p>Ses propres types, aucun du cadre : pas de {@code Pageable}, pas de
 * {@code Specification} (§18.3 #4).
 */
public record NcExportFilter(
        NcOrigin origin,
        List<NcStatus> status,
        NcSeverity severity,
        NcCategory category,
        String subcategoryCode,
        UUID productId,
        String search) {

    public NcExportFilter {
        status = status == null ? List.of() : List.copyOf(status);
    }
}
