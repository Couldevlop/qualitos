package com.openlab.qualitos.core.contributor.infrastructure;

import com.openlab.qualitos.core.contributor.domain.ConsultantCensus;
import com.openlab.qualitos.core.contributor.domain.MemberCensus;
import com.openlab.qualitos.core.contributor.domain.MemberSeat;

import java.time.LocalDate;
import java.util.UUID;

/** Les deux décomptes de la licence, lus en base (ADR 0162). */
class JpaContributorCensus implements MemberCensus, ConsultantCensus {

    private final ContributorCensusJpaRepository repository;

    JpaContributorCensus(ContributorCensusJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public long activeContributors(UUID tenantId) {
        return repository.countActiveHolding(tenantId, MemberSeat.WRITING_ROLES);
    }

    @Override
    public long activeMembers(UUID tenantId) {
        return repository.countActive(tenantId);
    }

    @Override
    public long interveningConsultants(UUID tenantId, LocalDate day) {
        return repository.countInterveningConsultants(tenantId, day);
    }

    @Override
    public long consultantsOpenedBy(UUID firmId) {
        return repository.countConsultantsOpenedBy(firmId);
    }
}
