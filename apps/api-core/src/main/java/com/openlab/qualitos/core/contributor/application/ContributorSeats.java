package com.openlab.qualitos.core.contributor.application;

import com.openlab.qualitos.core.contributor.domain.ConsultantCensus;
import com.openlab.qualitos.core.contributor.domain.MemberCensus;
import com.openlab.qualitos.core.contributor.domain.MemberSeat;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Les places de contributeurs d'un client (ADR 0162) : combien sont prises, et
 * si un changement de membre en prend une de plus que la licence n'en couvre.
 *
 * <p>Seul un changement qui PREND une place est vérifié : un membre qui arrive
 * avec un rôle d'écriture, un lecteur qui en reçoit un, un contributeur
 * réactivé. Ajouter un lecteur, retirer un rôle, désactiver un compte ne sont
 * jamais refusés, même au-delà du plafond.
 */
public class ContributorSeats {

    private final MemberCensus members;
    private final ConsultantCensus consultants;
    private final SeatLimit limit;
    private final Clock clock;

    public ContributorSeats(MemberCensus members, ConsultantCensus consultants, SeatLimit limit, Clock clock) {
        this.members = members;
        this.consultants = consultants;
        this.limit = limit;
        this.clock = clock;
    }

    /** Les places prises aujourd'hui chez ce client, et ses lecteurs. */
    public ContributorUsage usage(UUID tenantId) {
        long contributeurs = members.activeContributors(tenantId);
        long lecteurs = members.activeMembers(tenantId) - contributeurs;
        return new ContributorUsage(contributeurs, consultants.interveningConsultants(tenantId, today()), lecteurs);
    }

    /**
     * Refuse le passage de {@code before} à {@code after} s'il prend une place
     * que la licence ne couvre pas. À appeler AVANT d'écrire quoi que ce soit.
     */
    public void ensureRoomFor(UUID tenantId, MemberSeat before, MemberSeat after) {
        if (!MemberSeat.takesOneMore(before, after)) {
            return;
        }
        limit.ensureRoomForOneMore(members.activeContributors(tenantId)
                + consultants.interveningConsultants(tenantId, today()));
    }

    /**
     * Refuse un accord {@code INTERVENE} accordé à ce cabinet s'il fait entrer
     * plus de consultants que la licence n'a de places libres. À appeler AVANT
     * d'accorder.
     */
    public void ensureRoomForFirm(UUID tenantId, UUID firmId) {
        long arrivants = consultants.consultantsOpenedBy(firmId);
        if (arrivants <= 0) {
            return;
        }
        long avant = members.activeContributors(tenantId) + consultants.interveningConsultants(tenantId, today());
        // Le plafond juge « avant l'arrivée d'un de plus » : le dernier arrivant
        // trouve les autres déjà là.
        limit.ensureRoomForOneMore(avant + arrivants - 1);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
