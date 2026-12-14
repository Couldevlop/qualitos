package com.openlab.qualitos.core.edition;

import com.openlab.qualitos.licensing.application.Licensing;
import com.openlab.qualitos.licensing.domain.License;

/**
 * Le nombre de contributeurs que couvre la licence (ADR 0082, ADR 0162).
 *
 * <p>Le champ {@code maxUsers} de la licence signée garde son nom, pour que les
 * licences déjà émises restent valables ; il plafonne désormais les
 * CONTRIBUTEURS (membres qui écrivent et consultants qui interviennent), les
 * lecteurs n'étant pas limités. C'est {@code ContributorSeats} qui décide quand
 * une place est prise et compte les contributeurs. Sans plafond (SaaS, ou
 * licence « sans limite »), rien n'est vérifié.
 */
@FunctionalInterface
public interface MemberLimit {

    MemberLimit NONE = activeMembers -> { };

    /**
     * @param activeMembers les contributeurs AVANT l'arrivée du nouveau
     * @throws EditionExceptions.MemberLimitReached si la place manque
     */
    void ensureRoomForOneMore(long activeMembers);

    /** Le plafond de la licence on-premise ; aucun en SaaS. */
    static MemberLimit of(Licensing licensing) {
        if (!licensing.isOnPrem()) {
            return NONE;
        }
        return activeMembers -> licensing.state().licenseOpt()
                .filter(l -> !l.unlimitedUsers())
                .map(License::maxUsers)
                .filter(max -> activeMembers >= max)
                .ifPresent(max -> {
                    throw new EditionExceptions.MemberLimitReached(max);
                });
    }
}
