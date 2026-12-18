package com.openlab.qualitos.quality.procedure.application;

import java.util.Optional;
import java.util.UUID;

/**
 * L'annuaire du client : une personne se choisit dans l'annuaire et s'affiche par son
 * nom, jamais par un identifiant ni un texte libre.
 *
 * <p>Un compte absent rend vide ; un annuaire injoignable lève
 * {@link ProcedureDirectoryUnavailableException}.
 */
public interface DirectoryPort {

    Optional<Person> find(UUID accountId);

    /** Ce que l'annuaire dit d'un compte. */
    record Person(String displayName, String email) {
    }
}
