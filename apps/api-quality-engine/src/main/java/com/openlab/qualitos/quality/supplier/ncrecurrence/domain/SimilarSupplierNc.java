package com.openlab.qualitos.quality.supplier.ncrecurrence.domain;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Un écart fournisseur antérieur, tel qu'on le présente au lecteur pour qu'il
 * le reconnaisse — ou l'écarte.
 *
 * <p>Le DESCRIPTIF accompagne la référence : c'est lui qui permet de
 * reconnaître sans ouvrir la fiche. Une liste de références nues forcerait à
 * sortir de l'écran de saisie pour chaque candidat, et le geste y perdrait.
 */
public record SimilarSupplierNc(UUID id, String reference, String description,
                                String severity, String status, LocalDate detectedOn) {

    public SimilarSupplierNc {
        if (id == null) {
            throw new IllegalArgumentException("Un ecart propose porte un identifiant");
        }
    }
}
