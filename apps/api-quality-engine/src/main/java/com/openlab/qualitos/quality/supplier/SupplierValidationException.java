package com.openlab.qualitos.quality.supplier;

/**
 * Saisie refusée sur un écart fournisseur : une donnée que le serveur ne peut
 * pas accepter, et dont la correction appartient à l'appelant.
 *
 * <p>Distincte de {@link SupplierStateException}, qui dit qu'un ÉTAT interdit
 * l'opération (409) : ici, c'est la demande elle-même qui est mal formée (400).
 */
public class SupplierValidationException extends RuntimeException {
    public SupplierValidationException(String message) { super(message); }
}
