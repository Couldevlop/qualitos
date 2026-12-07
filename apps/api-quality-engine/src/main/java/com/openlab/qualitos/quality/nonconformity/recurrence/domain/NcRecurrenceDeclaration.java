package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Ce que le lecteur déclare : les écarts antérieurs qu'il reconnaît, et la date
 * de fabrication du produit mis en cause.
 *
 * <p><b>L'invariant est ici, pas dans l'écran</b> (§18.3 #1) : dès qu'un écart
 * antérieur est coché, la date de fabrication devient exigible. C'est elle qui
 * décide ensuite si la récidive est survenue AVANT ou APRÈS la clôture de la
 * CAPA censée l'avoir traitée — et de ce partage dépend le verdict d'efficacité.
 * Sans elle, une récidive déclarée ne mesure rien ; elle encombre.
 *
 * <p>L'API est publique et la file hors-ligne du mobile rejoue par le même
 * chemin (§13.1) : une règle qui ne vivrait que dans le formulaire ne serait pas
 * une règle.
 */
public record NcRecurrenceDeclaration(List<UUID> previousNcIds, LocalDate manufacturedOn) {

    /** Au-delà, ce n'est plus une reconnaissance, c'est une sélection en masse. */
    public static final int MAX_LINKS = 20;

    /** Rien n'a été reconnu : l'écart est nouveau. */
    public static final NcRecurrenceDeclaration NONE = new NcRecurrenceDeclaration(List.of(), null);

    public NcRecurrenceDeclaration {
        previousNcIds = previousNcIds == null ? List.of() : List.copyOf(dedupliquer(previousNcIds));
        if (previousNcIds.size() > MAX_LINKS) {
            throw new IllegalArgumentException(
                    "Au plus " + MAX_LINKS + " ecarts anterieurs peuvent etre reconnus");
        }
        if (!previousNcIds.isEmpty() && manufacturedOn == null) {
            throw new IllegalArgumentException(
                    "La date de fabrication est exigee des qu'un ecart anterieur est reconnu");
        }
    }

    private static Set<UUID> dedupliquer(List<UUID> ids) {
        Set<UUID> uniques = new LinkedHashSet<>();
        for (UUID id : ids) {
            if (id == null) {
                throw new IllegalArgumentException("Un ecart anterieur reconnu porte un identifiant");
            }
            uniques.add(id);
        }
        return uniques;
    }

    public boolean declaresRecurrence() {
        return !previousNcIds.isEmpty();
    }
}
