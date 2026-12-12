package com.openlab.qualitos.quality.dashboards.export.application;

import com.openlab.qualitos.quality.dashboards.export.domain.PartnerCoBranding;

import java.util.Optional;

/**
 * Port — la marque de cabinet que doit porter le rapport de la requête en cours
 * (ADR 0160).
 *
 * <p>Vide hors session déléguée : un membre du client produit ses rapports au
 * nom du seul client. En session déléguée, la réponse dépend de ce que le
 * client a accepté sur l'accord de la session.
 */
public interface ReportCoBrandingPort {

    /**
     * @throws CoBrandingUnavailableException si la marque due ne peut pas être
     *                                        lue : le rapport n'est pas produit
     */
    Optional<PartnerCoBranding> forCurrentRequest();

    /**
     * La marque d'un cabinet n'a pas pu être lue alors que la requête est
     * déléguée. Produire le rapport sans elle trahirait en silence ce que le
     * client a accepté ; le produire avec une marque supposée serait pire.
     */
    class CoBrandingUnavailableException extends RuntimeException {
        public CoBrandingUnavailableException(String message) {
            super(message);
        }
    }
}
