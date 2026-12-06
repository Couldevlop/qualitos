package com.openlab.qualitos.quality.supplier.ncrecurrence.domain;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

/**
 * Les écarts fournisseur antérieurs que le lecteur a RECONNUS.
 *
 * <p>Pas de date de fabrication ici, contrairement aux écarts internes : sur une
 * livraison, ce qui situe le défaut dans le temps est le LOT, déjà saisi. La
 * date de fabrication d'un écart interne sert à trancher si la récidive est née
 * avant ou après la clôture d'une CAPA ; un écart fournisseur n'ouvre pas ce
 * verdict-là.
 *
 * <p>L'invariant tient sur l'objet et non sur l'écran : l'API est publique.
 */
public record SupplierNcRecurrenceDeclaration(List<UUID> previousNcIds) {

    /**
     * Au-delà, ce n'est plus une reconnaissance mais un geste en masse : la
     * liste proposée est bornée à dix, et vingt liens posés d'un coup ne
     * viennent d'aucune relecture.
     */
    public static final int MAX_LINKS = 20;

    public static final SupplierNcRecurrenceDeclaration NONE =
            new SupplierNcRecurrenceDeclaration(List.of());

    public SupplierNcRecurrenceDeclaration {
        List<UUID> recus = previousNcIds == null ? List.of() : previousNcIds;
        for (UUID id : recus) {
            if (id == null) {
                throw new IllegalArgumentException("Un ecart reconnu porte un identifiant");
            }
        }
        // Le meme ecart coche deux fois ne compte qu'une fois : deux liens
        // identiques feraient compter deux fois la meme recidive.
        List<UUID> sansDoublon = new ArrayList<>(new LinkedHashSet<>(recus));
        if (sansDoublon.size() > MAX_LINKS) {
            throw new IllegalArgumentException(
                    "Au plus " + MAX_LINKS + " ecarts anterieurs peuvent etre reconnus");
        }
        previousNcIds = List.copyOf(sansDoublon);
    }

    public boolean declaresRecurrence() {
        return !previousNcIds.isEmpty();
    }
}
