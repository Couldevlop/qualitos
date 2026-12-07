package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Un écart antérieur présenté au lecteur, pour qu'il dise si c'est le même
 * problème.
 *
 * <p>Le TITRE accompagne la référence, et ce n'est pas un ornement : une liste
 * de références nues (« Ext-NC-2026-0003 ») ne se relit pas, elle se coche au
 * hasard. Le titre est ce qui permet de reconnaître — ou d'écarter — un écart
 * sans ouvrir sa fiche.
 */
public record SimilarNc(UUID id, String reference, String title, String severity,
                        Instant detectedAt) {

    public SimilarNc {
        if (id == null) {
            throw new IllegalArgumentException("Un ecart propose porte un identifiant");
        }
    }
}
