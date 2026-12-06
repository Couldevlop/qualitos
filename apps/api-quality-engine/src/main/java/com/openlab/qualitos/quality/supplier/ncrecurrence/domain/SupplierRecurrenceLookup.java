package com.openlab.qualitos.quality.supplier.ncrecurrence.domain;

import java.util.UUID;

/**
 * Ce qui définit « le même problème » sur un écart fournisseur : QUATRE champs.
 *
 * <p>Le FOURNISSEUR en fait partie, et c'est ce qui distingue ce registre de
 * celui des écarts internes. Deux fournisseurs peuvent livrer la même pièce
 * avec le même défaut sans que ce soit le même problème : ce sont deux
 * problèmes, chez deux entreprises, et les confondre ferait porter à l'un la
 * récidive de l'autre — donc une dégradation de note qu'il n'a pas méritée.
 *
 * <p>La GRAVITÉ est hors du rapprochement, comme pour les écarts internes : un
 * défaut mineur qui revient en majeur reste le même défaut, et c'est le cas
 * qu'il importe le plus de montrer — il dit que le problème s'aggrave.
 */
public record SupplierRecurrenceLookup(UUID supplierId, String category,
                                       String natureCode, String partNumber) {

    public SupplierRecurrenceLookup {
        if (supplierId == null) {
            throw new IllegalArgumentException("Le fournisseur est exige");
        }
        if (category == null || category.isBlank()) {
            throw new IllegalArgumentException("La categorie est exigee");
        }
        if (natureCode == null || natureCode.isBlank()) {
            throw new IllegalArgumentException("La nature du constat est exigee");
        }
        if (partNumber == null || partNumber.isBlank()) {
            throw new IllegalArgumentException("La reference de piece est exigee");
        }
        category = category.strip();
        natureCode = natureCode.strip();
        partNumber = partNumber.strip();
    }

    /**
     * Le classement, ou {@code null} s'il est incomplet.
     *
     * <p>Un classement incomplet n'est pas une erreur : l'écran interroge à
     * chaque choix, et la question n'a de réponse qu'une fois les quatre champs
     * posés.
     */
    public static SupplierRecurrenceLookup ofNullable(UUID supplierId, String category,
                                                      String natureCode, String partNumber) {
        if (supplierId == null
                || category == null || category.isBlank()
                || natureCode == null || natureCode.isBlank()
                || partNumber == null || partNumber.isBlank()) {
            return null;
        }
        return new SupplierRecurrenceLookup(supplierId, category, natureCode, partNumber);
    }
}
