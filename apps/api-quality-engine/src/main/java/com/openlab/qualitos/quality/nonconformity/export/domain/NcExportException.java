package com.openlab.qualitos.quality.nonconformity.export.domain;

import java.util.List;

/**
 * Une extraction refusée, pour une raison qui se dit au demandeur.
 *
 * <p>Le TYPE autorise l'affichage : le reste des erreurs du serveur ne se
 * montre pas (OWASP A09), et c'est pourquoi un refus destiné à être lu porte
 * sa propre classe. Chaque raison nomme le geste qui lève le refus (ADR 0148) :
 * « cochez au moins une colonne » se corrige, « bad request » non.
 */
public class NcExportException extends RuntimeException {

    private final List<String> reasons;

    public NcExportException(String message, List<String> reasons) {
        super(message);
        this.reasons = List.copyOf(reasons);
    }

    public List<String> reasons() {
        return reasons;
    }
}
