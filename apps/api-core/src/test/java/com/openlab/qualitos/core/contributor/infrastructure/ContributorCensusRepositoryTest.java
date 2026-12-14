package com.openlab.qualitos.core.contributor.infrastructure;

import com.openlab.qualitos.core.contributor.application.ContributorSeats;
import com.openlab.qualitos.core.contributor.application.ContributorUsage;
import com.openlab.qualitos.core.edition.EditionExceptions;
import com.openlab.qualitos.core.contributor.domain.MemberSeat;
import com.openlab.qualitos.core.partner.EngagementScope;
import com.openlab.qualitos.core.partner.EngagementStatus;
import com.openlab.qualitos.core.partner.FirmKind;
import com.openlab.qualitos.core.partner.PartnerConsultant;
import com.openlab.qualitos.core.partner.PartnerConsultantRepository;
import com.openlab.qualitos.core.partner.PartnerEngagement;
import com.openlab.qualitos.core.partner.PartnerEngagementRepository;
import com.openlab.qualitos.core.partner.PartnerFirm;
import com.openlab.qualitos.core.partner.PartnerFirmRepository;
import com.openlab.qualitos.core.user.AppUser;
import com.openlab.qualitos.core.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Les décomptes de la licence sur une vraie base (H2, mode PostgreSQL) : les
 * requêtes JPQL, les dates de l'accord, la frontière entre clients.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DisplayName("Décompte des contributeurs sur base (ADR 0162)")
class ContributorCensusRepositoryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-14T09:00:00Z"), ZoneOffset.UTC);

    @Autowired
    private ContributorCensusJpaRepository repository;
    @Autowired
    private UserRepository users;
    @Autowired
    private PartnerFirmRepository firms;
    @Autowired
    private PartnerConsultantRepository consultants;
    @Autowired
    private PartnerEngagementRepository engagements;

    private final UUID acme = UUID.randomUUID();
    private final UUID globex = UUID.randomUUID();
    private JpaContributorCensus census;

    @BeforeEach
    void setUp() {
        census = new JpaContributorCensus(repository);
    }

    private void member(UUID tenant, boolean active, String... roles) {
        users.saveAndFlush(AppUser.builder()
                .tenantId(tenant)
                .keycloakId(UUID.randomUUID().toString())
                .email(UUID.randomUUID() + "@acme.com")
                .roles(new HashSet<>(Set.of(roles)))
                .active(active)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build());
    }

    private PartnerFirm firm(String slug, FirmKind kind, boolean active) {
        return firms.saveAndFlush(PartnerFirm.builder().slug(slug).name(slug).kind(kind).active(active).build());
    }

    private void consultant(PartnerFirm firm, boolean active) {
        consultants.saveAndFlush(PartnerConsultant.builder().firmId(firm.getId())
                .displayName("Consultant").email(UUID.randomUUID() + "@cabinet.fr").active(active).build());
    }

    private void engagement(UUID tenant, PartnerFirm firm, EngagementScope scope, EngagementStatus status,
                            LocalDate startsOn, LocalDate endsOn) {
        engagements.saveAndFlush(PartnerEngagement.builder().tenantId(tenant).firmId(firm.getId())
                .scope(scope).status(status).startsOn(startsOn).endsOn(endsOn)
                .proposedAt(Instant.now()).build());
    }

    @Test
    @DisplayName("membres : un contributeur compte une fois, les lecteurs et les comptes désactivés non")
    void members() {
        member(acme, true, "user");
        member(acme, true, "quality_manager", "admin_tenant");
        member(acme, true, "auditor", "user");
        member(acme, true, "auditor");
        member(acme, true, "external_auditor");
        member(acme, false, "admin_tenant");
        member(globex, true, "user");

        assertThat(census.activeContributors(acme)).isEqualTo(3);
        assertThat(census.activeMembers(acme)).isEqualTo(5);
        assertThat(census.activeContributors(globex)).isEqualTo(1);
    }

    @Test
    @DisplayName("consultants : seuls ceux d'un cabinet partenaire actif sous accord INTERVENE en vigueur ce jour")
    void consultants() {
        PartnerFirm alpha = firm("alpha", FirmKind.PARTNER, true);
        consultant(alpha, true);
        consultant(alpha, true);
        consultant(alpha, false);
        engagement(acme, alpha, EngagementScope.INTERVENE, EngagementStatus.GRANTED, TODAY.minusDays(3), TODAY);

        PartnerFirm lecture = firm("lecture", FirmKind.PARTNER, true);
        consultant(lecture, true);
        engagement(acme, lecture, EngagementScope.READ, EngagementStatus.GRANTED, null, null);

        PartnerFirm suspendu = firm("suspendu", FirmKind.PARTNER, false);
        consultant(suspendu, true);
        engagement(acme, suspendu, EngagementScope.INTERVENE, EngagementStatus.GRANTED, null, null);

        PartnerFirm editeur = firm("editeur", FirmKind.PUBLISHER, true);
        consultant(editeur, true);
        engagement(acme, editeur, EngagementScope.INTERVENE, EngagementStatus.GRANTED, null, null);

        PartnerFirm echu = firm("echu", FirmKind.PARTNER, true);
        consultant(echu, true);
        engagement(acme, echu, EngagementScope.INTERVENE, EngagementStatus.GRANTED, null, TODAY.minusDays(1));

        PartnerFirm futur = firm("futur", FirmKind.PARTNER, true);
        consultant(futur, true);
        engagement(acme, futur, EngagementScope.INTERVENE, EngagementStatus.GRANTED, TODAY.plusDays(1), null);

        PartnerFirm propose = firm("propose", FirmKind.PARTNER, true);
        consultant(propose, true);
        engagement(acme, propose, EngagementScope.INTERVENE, EngagementStatus.PROPOSED, null, null);

        PartnerFirm repris = firm("repris", FirmKind.PARTNER, true);
        consultant(repris, true);
        engagement(acme, repris, EngagementScope.INTERVENE, EngagementStatus.REVOKED, null, null);

        // Le même cabinet chez un autre client ne compte pas chez acme, et inversement.
        engagement(globex, alpha, EngagementScope.INTERVENE, EngagementStatus.GRANTED, null, null);

        assertThat(census.interveningConsultants(acme, TODAY)).isEqualTo(2);
        assertThat(census.interveningConsultants(globex, TODAY)).isEqualTo(2);
        assertThat(census.interveningConsultants(acme, TODAY.plusDays(1)))
                .as("l'accord d'alpha s'est terminé, celui de futur commence").isEqualTo(1);

        assertThat(census.consultantsOpenedBy(alpha.getId())).as("fiches actives d'alpha").isEqualTo(2);
        assertThat(census.consultantsOpenedBy(suspendu.getId())).as("cabinet suspendu").isZero();
        assertThat(census.consultantsOpenedBy(editeur.getId())).as("équipe éditeur").isZero();
        assertThat(census.consultantsOpenedBy(UUID.randomUUID())).as("cabinet inconnu").isZero();
    }

    @Test
    @DisplayName("bout en bout : l'usage et le refus au plafond, membres et consultants confondus")
    void endToEnd() {
        member(acme, true, "user");
        member(acme, true, "auditor");
        PartnerFirm alpha = firm("alpha", FirmKind.PARTNER, true);
        consultant(alpha, true);
        engagement(acme, alpha, EngagementScope.INTERVENE, EngagementStatus.GRANTED, null, null);
        ContributorSeats seats = new ContributorSeats(census, census, before -> {
            if (before >= 2) {
                throw new EditionExceptions.MemberLimitReached(2);
            }
        }, CLOCK);

        assertThat(seats.usage(acme)).isEqualTo(new ContributorUsage(1, 1, 1));
        assertThatThrownBy(() -> seats.ensureRoomFor(acme, MemberSeat.NONE, new MemberSeat(Set.of("user"), true)))
                .isInstanceOf(EditionExceptions.MemberLimitReached.class);
        seats.ensureRoomFor(acme, MemberSeat.NONE, new MemberSeat(Set.of("auditor"), true));
    }

    @Test
    @DisplayName("le câblage Spring rend un service branché sur le plafond de l'édition")
    void beanConfiguration() {
        ContributorSeats seats = new ContributorBeanConfiguration().contributorSeats(repository,
                before -> { }, CLOCK);
        member(acme, true, "user");
        assertThat(seats.usage(acme).members()).isEqualTo(1);
    }
}
