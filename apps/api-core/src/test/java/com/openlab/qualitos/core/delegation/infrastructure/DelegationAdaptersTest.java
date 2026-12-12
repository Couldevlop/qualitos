package com.openlab.qualitos.core.delegation.infrastructure;

import com.openlab.qualitos.core.delegation.domain.AccessGrant;
import com.openlab.qualitos.core.delegation.domain.DelegateKind;
import com.openlab.qualitos.core.delegation.domain.DelegatedSession;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.core.delegation.domain.DelegationScope;
import com.openlab.qualitos.core.delegation.domain.SessionEndReason;
import com.openlab.qualitos.core.partner.EngagementScope;
import com.openlab.qualitos.core.partner.EngagementStatus;
import com.openlab.qualitos.core.partner.FirmKind;
import com.openlab.qualitos.core.partner.PartnerAccessService;
import com.openlab.qualitos.core.partner.PartnerConsultant;
import com.openlab.qualitos.core.partner.PartnerConsultantRepository;
import com.openlab.qualitos.core.partner.PartnerEngagement;
import com.openlab.qualitos.core.partner.PartnerEngagementRepository;
import com.openlab.qualitos.core.partner.PartnerExceptions;
import com.openlab.qualitos.core.partner.PartnerFirm;
import com.openlab.qualitos.core.partner.PartnerFirmRepository;
import com.openlab.qualitos.core.platformaudit.PlatformAuditAction;
import com.openlab.qualitos.core.platformaudit.PlatformAuditService;
import com.openlab.qualitos.core.tenant.Tenant;
import com.openlab.qualitos.core.tenant.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Les adaptateurs de la délégation, dépendances simulées. */
class DelegationAdaptersTest {

    private static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");
    private static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    private static final UUID ACCOUNT = UUID.fromString("00000000-0000-0000-0000-00000000b001");
    private static final UUID ENGAGEMENT = UUID.fromString("00000000-0000-0000-0000-00000000e001");
    private static final UUID FIRM = UUID.fromString("00000000-0000-0000-0000-00000000f001");

    private static DelegatedSession session() {
        AccessGrant g = new AccessGrant(ENGAGEMENT, TENANT, "Client SA", FIRM, "Cabinet Alpha",
                DelegateKind.PUBLISHER, UUID.randomUUID(), ACCOUNT, "Jeanne Martin",
                DelegationScope.READ, LocalDate.of(2027, 1, 1));
        return DelegatedSession.open(UUID.randomUUID(), g, NOW, ZoneOffset.UTC);
    }

    @Nested
    @DisplayName("l'accès d'un cabinet, consulté chez le domaine partenaire")
    class Acces {

        private PartnerAccessService service;
        private PartnerEngagementRepository engagements;
        private PartnerConsultantRepository consultants;
        private PartnerFirmRepository firms;
        private TenantRepository tenants;
        private PartnerAccessAdapter adapter;
        private PartnerEngagement accord;

        @BeforeEach
        void setUp() {
            service = mock(PartnerAccessService.class);
            engagements = mock(PartnerEngagementRepository.class);
            consultants = mock(PartnerConsultantRepository.class);
            firms = mock(PartnerFirmRepository.class);
            tenants = mock(TenantRepository.class);
            adapter = new PartnerAccessAdapter(service, engagements, consultants, firms, tenants);
            accord = PartnerEngagement.builder().id(ENGAGEMENT).tenantId(TENANT).firmId(FIRM)
                    .scope(EngagementScope.INTERVENE).status(EngagementStatus.GRANTED)
                    .startsOn(LocalDate.of(2026, 12, 1)).endsOn(LocalDate.of(2027, 2, 28)).build();
        }

        @Test
        @DisplayName("l'accord en vigueur de son cabinet ouvre un accès, noms figés")
        void accorde() {
            when(engagements.findById(ENGAGEMENT)).thenReturn(Optional.of(accord));
            when(service.requireAccess(ACCOUNT, TENANT, false)).thenReturn(accord);
            PartnerConsultant fiche = PartnerConsultant.builder().id(UUID.randomUUID()).firmId(FIRM)
                    .accountId(ACCOUNT).displayName("Jeanne Martin").email("j@a.fr").active(true).build();
            when(consultants.findByAccountId(ACCOUNT)).thenReturn(Optional.of(fiche));
            PartnerFirm cabinet = PartnerFirm.builder().id(FIRM).slug("alpha").name("Cabinet Alpha")
                    .kind(FirmKind.PUBLISHER).active(true).build();
            when(firms.findById(FIRM)).thenReturn(Optional.of(cabinet));
            Tenant client = new Tenant();
            client.setName("Client SA");
            when(tenants.findById(TENANT)).thenReturn(Optional.of(client));

            AccessGrant g = adapter.grantFor(ACCOUNT, ENGAGEMENT);

            assertThat(g.tenantId()).isEqualTo(TENANT);
            assertThat(g.tenantName()).isEqualTo("Client SA");
            assertThat(g.firmName()).isEqualTo("Cabinet Alpha");
            assertThat(g.kind()).isEqualTo(DelegateKind.PUBLISHER);
            assertThat(g.consultantName()).isEqualTo("Jeanne Martin");
            assertThat(g.scope()).isEqualTo(DelegationScope.INTERVENE);
            assertThat(g.endsOn()).isEqualTo(LocalDate.of(2027, 2, 28));
        }

        @Test
        @DisplayName("un accord inconnu, ou sans identifiant : refusé, sans dire s'il existe")
        void inconnu() {
            when(engagements.findById(ENGAGEMENT)).thenReturn(Optional.empty());
            assertThatThrownBy(() -> adapter.grantFor(ACCOUNT, ENGAGEMENT))
                    .isInstanceOf(DelegationRefusedException.class);
            assertThatThrownBy(() -> adapter.grantFor(ACCOUNT, null))
                    .isInstanceOf(DelegationRefusedException.class);
        }

        @Test
        @DisplayName("l'accord d'un autre cabinet chez le même client : refusé")
        void autre_cabinet() {
            when(engagements.findById(ENGAGEMENT)).thenReturn(Optional.of(accord));
            PartnerEngagement leSien = PartnerEngagement.builder().id(UUID.randomUUID()).tenantId(TENANT)
                    .firmId(UUID.randomUUID()).scope(EngagementScope.READ).build();
            when(service.requireAccess(ACCOUNT, TENANT, false)).thenReturn(leSien);
            assertThatThrownBy(() -> adapter.grantFor(ACCOUNT, ENGAGEMENT))
                    .isInstanceOf(DelegationRefusedException.class);
        }

        @Test
        @DisplayName("le refus du domaine partenaire remonte avec sa raison")
        void refus_partenaire() {
            when(engagements.findById(ENGAGEMENT)).thenReturn(Optional.of(accord));
            when(service.requireAccess(ACCOUNT, TENANT, false))
                    .thenThrow(new PartnerExceptions.AccessNotGranted("Votre cabinet est suspendu."));
            assertThatThrownBy(() -> adapter.grantFor(ACCOUNT, ENGAGEMENT))
                    .isInstanceOf(DelegationRefusedException.class)
                    .hasMessage("Votre cabinet est suspendu.");
        }

        @Test
        @DisplayName("fiche ou cabinet disparus entre-temps : refusé")
        void fiche_disparue() {
            when(engagements.findById(ENGAGEMENT)).thenReturn(Optional.of(accord));
            when(service.requireAccess(ACCOUNT, TENANT, false)).thenReturn(accord);
            when(consultants.findByAccountId(ACCOUNT)).thenReturn(Optional.empty());
            assertThatThrownBy(() -> adapter.grantFor(ACCOUNT, ENGAGEMENT))
                    .isInstanceOf(DelegationRefusedException.class);

            when(consultants.findByAccountId(ACCOUNT)).thenReturn(Optional.of(
                    PartnerConsultant.builder().id(UUID.randomUUID()).displayName("x").email("x@x").build()));
            when(firms.findById(FIRM)).thenReturn(Optional.empty());
            assertThatThrownBy(() -> adapter.grantFor(ACCOUNT, ENGAGEMENT))
                    .isInstanceOf(DelegationRefusedException.class);
        }

        @Test
        @DisplayName("la revérification passe la portée au domaine partenaire et rend l'accord en vigueur")
        void recheck() {
            when(service.requireAccess(ACCOUNT, TENANT, true)).thenReturn(accord);
            assertThat(adapter.recheck(ACCOUNT, TENANT, true)).isEqualTo(ENGAGEMENT);
            verify(service).requireAccess(ACCOUNT, TENANT, true);

            when(service.requireAccess(ACCOUNT, TENANT, false))
                    .thenThrow(new PartnerExceptions.AccessNotGranted("non"));
            assertThatThrownBy(() -> adapter.recheck(ACCOUNT, TENANT, false))
                    .isInstanceOf(DelegationRefusedException.class);
        }
    }

    @Nested
    @DisplayName("la persistance")
    class Persistance {

        @Test
        @DisplayName("une session fait l'aller-retour vers la ligne sans rien perdre")
        void aller_retour() {
            DelegatedSessionJpaRepository jpa = mock(DelegatedSessionJpaRepository.class);
            when(jpa.save(any())).thenAnswer(i -> i.getArgument(0));
            DelegatedSessionRepositoryAdapter adapter = new DelegatedSessionRepositoryAdapter(jpa);
            DelegatedSession s = session();
            s.revokeByCustomer(TENANT, ACCOUNT, NOW);

            DelegatedSession relue = adapter.save(s);

            assertThat(relue.id()).isEqualTo(s.id());
            assertThat(relue.tenantId()).isEqualTo(TENANT);
            assertThat(relue.grant().firmName()).isEqualTo("Cabinet Alpha");
            assertThat(relue.grant().kind()).isEqualTo(DelegateKind.PUBLISHER);
            assertThat(relue.grant().consultantName()).isEqualTo("Jeanne Martin");
            assertThat(relue.expiresAt()).isEqualTo(s.expiresAt());
            assertThat(relue.endReason()).isEqualTo(SessionEndReason.REVOKED_BY_CUSTOMER);
            assertThat(relue.endedBy()).isEqualTo(ACCOUNT);
        }

        @Test
        @DisplayName("les lectures passent par le dépôt JPA")
        void lectures() {
            DelegatedSessionJpaRepository jpa = mock(DelegatedSessionJpaRepository.class);
            DelegatedSessionRepositoryAdapter adapter = new DelegatedSessionRepositoryAdapter(jpa);
            DelegatedSessionJpaEntity ligne = DelegatedSessionRepositoryAdapter.toEntity(session());
            when(jpa.findById(ligne.getId())).thenReturn(Optional.of(ligne));
            when(jpa.findTop200ByTenantIdOrderByOpenedAtDesc(TENANT)).thenReturn(List.of(ligne));
            when(jpa.findLiveByAccount(ACCOUNT, NOW)).thenReturn(List.of(ligne));

            assertThat(adapter.findById(ligne.getId())).isPresent();
            assertThat(adapter.findById(null)).isEmpty();
            assertThat(adapter.findByTenant(TENANT)).hasSize(1);
            assertThat(adapter.findLiveByAccount(ACCOUNT, NOW)).hasSize(1);
        }
    }

    @Nested
    @DisplayName("la piste de la plateforme")
    class Piste {

        @Test
        @DisplayName("ouverture, fin et reprise sont consignées sur la session, chez son client, sans nom de personne")
        void consigne() {
            PlatformAuditService trail = mock(PlatformAuditService.class);
            PlatformAuditDelegationAdapter adapter = new PlatformAuditDelegationAdapter(trail);
            DelegatedSession s = session();

            adapter.opened(s);
            adapter.closed(s);
            adapter.revoked(s);

            verify(trail).record(eq(PlatformAuditAction.PARTNER_SESSION_OPENED), eq("delegated_session"),
                    eq(s.id()), eq(TENANT), contains("portee READ"),
                    argThat(json -> json.contains("\"kind\":\"PUBLISHER\"") && !json.contains("Jeanne")));
            verify(trail).record(eq(PlatformAuditAction.PARTNER_SESSION_CLOSED), eq("delegated_session"),
                    eq(s.id()), eq(TENANT), any(), any());
            verify(trail).record(eq(PlatformAuditAction.PARTNER_SESSION_REVOKED), eq("delegated_session"),
                    eq(s.id()), eq(TENANT), any(), any());
        }
    }
}
