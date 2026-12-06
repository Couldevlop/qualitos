package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import java.util.UUID;

/**
 * Ce que le lecteur a le droit de voir des écarts du client (ADR 0081).
 *
 * <p>Sans le droit de « voir toutes les NC », on ne voit que celles qu'on a
 * déclarées. Le rapprochement de récidive est un CHEMIN DÉTOURNÉ vers ces
 * mêmes écarts : proposer à quelqu'un la liste des écarts d'un collègue, ou
 * lui ouvrir la cause racine de l'un d'eux dans une fenêtre de relecture,
 * contournerait la restriction aussi sûrement que la fiche elle-même. Et le
 * refus d'un lien vers un écart qu'on n'a pas le droit de voir RÉVÉLERAIT son
 * existence : il faut qu'un tel écart soit, pour ce lecteur, introuvable.
 *
 * <p>La portée entre donc par un port, et traverse jusqu'à la requête : un
 * filtre posé en mémoire après coup laisserait la base rendre les lignes, et
 * la pagination mentirait.
 */
public record ReaderScope(UUID onlyReporterId) {

    private static final ReaderScope TOUT = new ReaderScope(null);

    /** Le lecteur voit tous les écarts du client. */
    public static ReaderScope all() {
        return TOUT;
    }

    /** Le lecteur ne voit que les écarts qu'il a déclarés. */
    public static ReaderScope onlyReportedBy(UUID reporterId) {
        if (reporterId == null) {
            throw new IllegalArgumentException("un lecteur restreint porte un identifiant");
        }
        return new ReaderScope(reporterId);
    }

    public boolean restricted() {
        return onlyReporterId != null;
    }

    /** Cet écart, déclaré par {@code reporterId}, est-il visible de ce lecteur ? */
    public boolean sees(UUID reporterId) {
        return !restricted() || onlyReporterId.equals(reporterId);
    }
}
