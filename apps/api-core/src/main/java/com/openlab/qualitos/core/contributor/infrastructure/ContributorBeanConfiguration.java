package com.openlab.qualitos.core.contributor.infrastructure;

import com.openlab.qualitos.core.contributor.application.ContributorSeats;
import com.openlab.qualitos.core.edition.MemberLimit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Câblage Spring des places de contributeurs (ADR 0162). */
@Configuration
public class ContributorBeanConfiguration {

    /** Le plafond reste celui de l'édition : même refus, même statut HTTP (409). */
    @Bean
    public ContributorSeats contributorSeats(ContributorCensusJpaRepository repository, MemberLimit memberLimit,
                                             Clock clock) {
        JpaContributorCensus census = new JpaContributorCensus(repository);
        return new ContributorSeats(census, census, memberLimit::ensureRoomForOneMore, clock);
    }
}
