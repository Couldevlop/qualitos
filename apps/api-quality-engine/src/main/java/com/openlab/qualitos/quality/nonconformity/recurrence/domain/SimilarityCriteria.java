package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import java.util.Optional;
import java.util.UUID;

/**
 * Les trois criteres qui font proposer un ecart passe a la relecture :
 * <b>categorie, nature du constat, produit</b>.
 *
 * <p><b>Ce qui n'en fait PAS partie, et c'est voulu : la severite.</b> La
 * specification l'ecrit noir sur blanc (« Severity is ignored for matching »),
 * et la raison est metier : le meme defaut est mineur une fois et critique la
 * suivante selon la piece ou le client qui le subit. Filtrer sur la severite
 * masquerait donc la recidive la plus interessante -- celle qui s'aggrave.
 *
 * <p><b>Pourquoi un {@link Optional} plutot qu'une exception</b> quand un
 * critere manque : un formulaire en cours de saisie n'est pas une anomalie.
 * Tant que les trois ne sont pas la, il n'y a rien a chercher -- l'ecran le dit
 * d'ailleurs a son lecteur (« Fill category and nature, then pick a product »).
 * Lever ici obligerait chaque appelant a se proteger d'un etat parfaitement
 * normal.
 */
public record SimilarityCriteria(String category, String subcategoryCode, UUID productId) {

    public SimilarityCriteria {
        if (category == null || category.isBlank()
                || subcategoryCode == null || subcategoryCode.isBlank()
                || productId == null) {
            throw new IllegalArgumentException(
                    "Une recherche de recidive exige la categorie, la nature du constat ET le produit");
        }
        category = category.trim();
        subcategoryCode = subcategoryCode.trim();
    }

    /**
     * Les criteres, ou rien du tout si l'un des trois manque encore.
     */
    public static Optional<SimilarityCriteria> from(String category, String subcategoryCode,
                                                    UUID productId) {
        if (category == null || category.isBlank()
                || subcategoryCode == null || subcategoryCode.isBlank()
                || productId == null) {
            return Optional.empty();
        }
        return Optional.of(new SimilarityCriteria(category, subcategoryCode, productId));
    }
}
