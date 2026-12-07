package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import java.util.UUID;

/**
 * Ce qui définit « le même problème » au moment de la saisie : la catégorie, la
 * nature fine, et le produit visé.
 *
 * <p><b>La sévérité n'en fait pas partie</b>, et c'est délibéré. Un défaut
 * mineur qui revient en majeur reste le même défaut — c'est même le cas le plus
 * intéressant à montrer, puisqu'il dit que le problème s'aggrave. L'inclure
 * aurait séparé deux écarts que tout le monde rapproche.
 *
 * <p>Les trois sont EXIGÉS. Un rapprochement sur deux critères ramènerait des
 * dizaines d'écarts sans rapport, et la liste présentée au lecteur ne serait
 * plus lue — ce qui reviendrait à ne rien présenter du tout.
 */
public record RecurrenceLookup(String category, String natureCode, UUID productId) {

    public RecurrenceLookup {
        if (category == null || category.isBlank()) {
            throw new IllegalArgumentException("La categorie est requise pour chercher une recidive");
        }
        if (natureCode == null || natureCode.isBlank()) {
            throw new IllegalArgumentException("La nature est requise pour chercher une recidive");
        }
        if (productId == null) {
            throw new IllegalArgumentException("Le produit est requis pour chercher une recidive");
        }
    }

    /**
     * La recherche n'a de sens qu'avec les trois critères. Plutôt qu'un
     * constructeur qui jette — l'écran appelle à chaque frappe, tant que le
     * formulaire est incomplet — cette fabrique rend {@code null} quand il
     * manque quelque chose, et l'appelant sait qu'il n'y a rien à chercher.
     */
    public static RecurrenceLookup ofNullable(String category, String natureCode, UUID productId) {
        boolean complet = category != null && !category.isBlank()
                && natureCode != null && !natureCode.isBlank()
                && productId != null;
        return complet ? new RecurrenceLookup(category, natureCode, productId) : null;
    }
}
