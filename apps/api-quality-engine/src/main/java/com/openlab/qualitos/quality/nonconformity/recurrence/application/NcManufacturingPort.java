package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ProductionReference;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Port -- l'ecriture, sur la fiche de l'ecart, de ce que la declaration de
 * recidive a fait saisir : la date de fabrication, et le lot ou l'OF.
 *
 * <p><b>Pourquoi un port et non un appel direct au service des ecarts :</b> ces
 * trois champs sont des colonnes de la non-conformite, qui vit dans un paquet
 * anterieur a la regle d'architecture (CLAUDE.md §18.3). Passer par un port
 * laisse ce module en quatre couches sans attendre que le voisin soit replie, et
 * sans l'importer -- la dependance va vers l'interieur, jamais l'inverse.
 */
public interface NcManufacturingPort {

    /**
     * @param manufacturedOn la date de fabrication ; {@code null} l'effacerait,
     *                       ce que l'appelant ne demande que lorsque la
     *                       declaration n'en porte pas
     * @param reference      le lot ou l'OF, ou {@code null}
     */
    void applyManufacturing(UUID tenantId, UUID ncId, LocalDate manufacturedOn,
                            ProductionReference reference);
}
