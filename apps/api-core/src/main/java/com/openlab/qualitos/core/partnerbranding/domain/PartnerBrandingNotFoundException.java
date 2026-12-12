package com.openlab.qualitos.core.partnerbranding.domain;

/**
 * Le cabinet ou l'accord visé n'existe pas — ou n'existe pas POUR CE CLIENT.
 *
 * <p>Les deux cas répondent la même chose, à dessein : dire « interdit » à un
 * client qui désigne l'accord d'un autre lui apprendrait que cet accord existe.
 */
public class PartnerBrandingNotFoundException extends RuntimeException {

    public PartnerBrandingNotFoundException(String message) {
        super(message);
    }
}
