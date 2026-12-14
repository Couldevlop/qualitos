package com.openlab.qualitos.core.contributor.application;

import com.openlab.qualitos.core.contributor.domain.ConsultantCensus;
import com.openlab.qualitos.core.contributor.domain.MemberCensus;
import com.openlab.qualitos.core.contributor.domain.MemberSeat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ContributorSeats — places prises et refus au plafond (ADR 0162)")
class ContributorSeatsTest {

    private static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-14T23:30:00Z"), ZoneOffset.UTC);

    /** Un client fictif : ses membres contributeurs, ses membres actifs, ses consultants. */
    private static final class FakeCensus implements MemberCensus, ConsultantCensus {
        long contributors;
        long members;
        long consultants;
        final List<LocalDate> days = new ArrayList<>();

        @Override
        public long activeContributors(UUID tenantId) {
            assertThat(tenantId).isEqualTo(TENANT);
            return contributors;
        }

        @Override
        public long activeMembers(UUID tenantId) {
            assertThat(tenantId).isEqualTo(TENANT);
            return members;
        }

        @Override
        public long interveningConsultants(UUID tenantId, LocalDate day) {
            assertThat(tenantId).isEqualTo(TENANT);
            days.add(day);
            return consultants;
        }

        long firm;

        @Override
        public long consultantsOpenedBy(UUID firmId) {
            return firm;
        }
    }

    /** Un plafond de 10, qui note ce qu'on lui demande. */
    private static final class FakeLimit implements SeatLimit {
        final List<Long> asked = new ArrayList<>();

        @Override
        public void ensureRoomForOneMore(long contributorsBefore) {
            asked.add(contributorsBefore);
            if (contributorsBefore >= 10) {
                throw new IllegalStateException("plein");
            }
        }
    }

    private FakeCensus census;
    private FakeLimit limit;
    private ContributorSeats seats;

    @BeforeEach
    void setUp() {
        census = new FakeCensus();
        limit = new FakeLimit();
        seats = new ContributorSeats(census, census, limit, CLOCK);
    }

    @Test
    @DisplayName("l'usage sépare membres et consultants, et compte les lecteurs à part")
    void usage() {
        census.contributors = 6;
        census.members = 20;
        census.consultants = 3;

        ContributorUsage u = seats.usage(TENANT);

        assertThat(u.members()).isEqualTo(6);
        assertThat(u.consultants()).isEqualTo(3);
        assertThat(u.contributors()).isEqualTo(9);
        assertThat(u.readers()).isEqualTo(14);
        assertThat(census.days).containsExactly(LocalDate.of(2026, 12, 14));
    }

    @Test
    @DisplayName("un contributeur qui arrive est vérifié contre membres ET consultants")
    void contributorCountsConsultants() {
        census.contributors = 7;
        census.consultants = 3;

        assertThatThrownBy(() -> seats.ensureRoomFor(TENANT, MemberSeat.NONE, new MemberSeat(Set.of("user"), true)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(limit.asked).containsExactly(10L);
    }

    @Test
    @DisplayName("sous le plafond, le contributeur passe")
    void underTheLimit() {
        census.contributors = 5;
        census.consultants = 4;

        seats.ensureRoomFor(TENANT, new MemberSeat(Set.of("auditor"), true), new MemberSeat(Set.of("user"), true));

        assertThat(limit.asked).containsExactly(9L);
    }

    @Test
    @DisplayName("un accord d'intervention fait entrer tout le cabinet : refusé s'il dépasse le plafond")
    void firmOverTheLimit() {
        census.contributors = 6;
        census.consultants = 1;
        census.firm = 4;

        assertThatThrownBy(() -> seats.ensureRoomForFirm(TENANT, UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(limit.asked).containsExactly(10L);
    }

    @Test
    @DisplayName("un cabinet qui tient dans les places libres passe ; un cabinet sans consultant ne demande rien")
    void firmFits() {
        census.contributors = 6;
        census.consultants = 1;
        census.firm = 3;
        seats.ensureRoomForFirm(TENANT, UUID.randomUUID());
        assertThat(limit.asked).containsExactly(9L);

        census.firm = 0;
        seats.ensureRoomForFirm(TENANT, UUID.randomUUID());
        assertThat(limit.asked).containsExactly(9L);
    }

    @Test
    @DisplayName("un lecteur, une désactivation, un changement entre rôles d'écriture ne demandent rien, même au-delà du plafond")
    void neverRefused() {
        census.contributors = 50;
        census.consultants = 5;

        seats.ensureRoomFor(TENANT, MemberSeat.NONE, new MemberSeat(Set.of("auditor"), true));
        seats.ensureRoomFor(TENANT, MemberSeat.NONE, new MemberSeat(Set.of("external_auditor"), true));
        seats.ensureRoomFor(TENANT, new MemberSeat(Set.of("user"), true), new MemberSeat(Set.of("user"), false));
        seats.ensureRoomFor(TENANT, new MemberSeat(Set.of("user"), true),
                new MemberSeat(Set.of("quality_manager"), true));
        seats.ensureRoomFor(TENANT, new MemberSeat(Set.of("user"), true), new MemberSeat(Set.of("auditor"), true));

        assertThat(limit.asked).isEmpty();
        assertThat(census.days).isEmpty();
    }
}
