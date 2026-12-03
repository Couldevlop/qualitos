package com.openlab.qualitos.quality.export.domain;

import java.util.List;

/**
 * UNE EXTRACTION REFUSÉE, et le refus est destiné à être lu.
 *
 * <p>Son type propre vaut autorisation d'affichage : la couche web n'expose au
 * demandeur que les messages des exceptions qui déclarent les porter (ADR
 * 0148), jamais un {@code detail} ni un {@code title}, qui peuvent trahir un
 * nom de classe ou une contrainte de base (OWASP A09).
 *
 * <p>{@code reasons} NOMME LE GESTE qui lève le refus. Un refus qui ne dit pas
 * quoi faire est un verrou sans clé : l'écran affiche « impossible », et celui
 * qui le lit n'a aucun moyen d'avancer.
 */
public class ExportRefusedException extends RuntimeException {

    private final transient List<String> reasons;

    public ExportRefusedException(String userMessage, List<String> reasons) {
        super(userMessage);
        this.reasons = reasons == null ? List.of() : List.copyOf(reasons);
    }

    /** La phrase destinée au demandeur. */
    public String userMessage() {
        return getMessage();
    }

    /** Ce qui lève le refus, geste par geste. */
    public List<String> reasons() {
        return reasons;
    }
}
