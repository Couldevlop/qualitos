package com.openlab.qualitos.core.contributor.domain;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Le décompte des consultants de cabinets partenaires qui peuvent écrire chez un
 * client (ADR 0162).
 *
 * <p>Un consultant compte s'il peut ouvrir, ce jour-là, une session déléguée qui
 * écrit (ADR 0158) : sa fiche est active, son cabinet est un cabinet PARTENAIRE
 * actif, et le client a accordé à ce cabinet un accord {@code INTERVENE} en
 * vigueur ce jour. L'accord porte sur le cabinet et non sur la personne : ce sont
 * donc toutes les personnes actives du cabinet qui comptent, chacune une fois.
 */
public interface ConsultantCensus {

    long interveningConsultants(UUID tenantId, LocalDate day);

    /**
     * Les consultants qu'un accord {@code INTERVENE} avec ce cabinet ferait entrer
     * aujourd'hui : ses fiches actives, si le cabinet est un PARTENAIRE actif ;
     * zéro sinon.
     */
    long consultantsOpenedBy(UUID firmId);
}
