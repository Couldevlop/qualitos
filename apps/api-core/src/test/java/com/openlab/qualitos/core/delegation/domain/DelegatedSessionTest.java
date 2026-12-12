package com.openlab.qualitos.core.delegation.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les invariants d'une session déléguée, sans Spring ni base (ADR 0158 §3). */
class DelegatedSessionTest {

    private static final ZoneId UTC = ZoneOffset.UTC;
    private static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-00000000a001");
    private static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    private static final UUID ACCOUNT = UUID.fromString("00000000-0000-0000-0000-00000000b001");

    static AccessGrant grant(DelegationScope scope, LocalDate endsOn) {
        return new AccessGrant(UUID.fromString("00000000-0000-0000-0000-00000000e001"), TENANT,
                "Client", UUID.fromString("00000000-0000-0000-0000-00000000f001"), "Cabinet Alpha",
                DelegateKind.PARTNER, UUID.fromString("00000000-0000-0000-0000-00000000d001"),
                ACCOUNT, "Jeanne Martin", scope, endsOn);
    }

    private static DelegatedSession ouverte(DelegationScope scope) {
        return DelegatedSession.open(SESSION, grant(scope, LocalDate.of(2027, 3, 1)), NOW, UTC);
    }

    @Nested
    @DisplayName("la durée")
    class Duree {

        @Test
        @DisplayName("huit heures au plus quand l'accord court encore")
        void huit_heures() {
            DelegatedSession s = ouverte(DelegationScope.READ);
            assertThat(s.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(8)));
            assertThat(s.openedAt()).isEqualTo(NOW);
            assertThat(s.statusAt(NOW)).isEqualTo(SessionStatus.OPEN);
        }

        @Test
        @DisplayName("jamais au-delà de minuit après le dernier jour de l'accord")
        void bornee_par_l_accord() {
            Instant soir = Instant.parse("2026-12-11T20:00:00Z");
            DelegatedSession s = DelegatedSession.open(SESSION,
                    grant(DelegationScope.READ, LocalDate.of(2026, 12, 11)), soir, UTC);
            assertThat(s.expiresAt()).isEqualTo(Instant.parse("2026-12-12T00:00:00Z"));
        }

        @Test
        @DisplayName("un accord échu n'ouvre aucune session")
        void accord_echu() {
            assertThatThrownBy(() -> DelegatedSession.open(SESSION,
                    grant(DelegationScope.READ, LocalDate.of(2026, 12, 10)), NOW, UTC))
                    .isInstanceOf(DelegationRefusedException.class)
                    .satisfies(e -> assertThat(((DelegationRefusedException) e).tenantId()).contains(TENANT));
        }

        @Test
        @DisplayName("un accord sans terme n'ouvre aucune session")
        void accord_sans_terme() {
            assertThatThrownBy(() -> DelegatedSession.open(SESSION,
                    grant(DelegationScope.READ, null), NOW, UTC))
                    .isInstanceOf(DelegationRefusedException.class);
        }

        @Test
        @DisplayName("une session échue n'est plus vivante")
        void echue() {
            DelegatedSession s = ouverte(DelegationScope.READ);
            Instant apres = s.expiresAt();
            assertThat(s.isLiveAt(apres)).isFalse();
            assertThat(s.statusAt(apres)).isEqualTo(SessionStatus.EXPIRED);
        }
    }

    @Nested
    @DisplayName("l'admission d'une requête")
    class Admission {

        @Test
        @DisplayName("le titulaire lit sous un accord de lecture")
        void lecture() {
            ouverte(DelegationScope.READ).admit(ACCOUNT, false, NOW);
        }

        @Test
        @DisplayName("une écriture est refusée sous un accord de lecture")
        void ecriture_refusee() {
            assertThatThrownBy(() -> ouverte(DelegationScope.READ).admit(ACCOUNT, true, NOW))
                    .isInstanceOf(DelegationRefusedException.class)
                    .hasMessageContaining("lecture");
        }

        @Test
        @DisplayName("une écriture passe sous un accord d'intervention")
        void ecriture_intervention() {
            ouverte(DelegationScope.INTERVENE).admit(ACCOUNT, true, NOW);
        }

        @Test
        @DisplayName("le jeton d'un autre compte est refusé")
        void autre_compte() {
            assertThatThrownBy(() -> ouverte(DelegationScope.READ).admit(UUID.randomUUID(), false, NOW))
                    .isInstanceOf(DelegationRefusedException.class)
                    .hasMessageContaining("n'appartient pas");
        }

        @Test
        @DisplayName("une session reprise par le client refuse la requête suivante")
        void reprise() {
            DelegatedSession s = ouverte(DelegationScope.READ);
            s.revokeByCustomer(TENANT, UUID.randomUUID(), NOW);
            assertThatThrownBy(() -> s.admit(ACCOUNT, false, NOW.plusSeconds(1)))
                    .isInstanceOf(DelegationRefusedException.class)
                    .hasMessageContaining("repris");
        }

        @Test
        @DisplayName("une session quittée refuse la requête suivante")
        void quittee() {
            DelegatedSession s = ouverte(DelegationScope.READ);
            s.closeByDelegate(ACCOUNT, NOW);
            assertThatThrownBy(() -> s.admit(ACCOUNT, false, NOW))
                    .isInstanceOf(DelegationRefusedException.class)
                    .hasMessageContaining("terminée");
        }
    }

    @Nested
    @DisplayName("la fin")
    class Fin {

        @Test
        @DisplayName("le titulaire quitte sa session, une seule fois")
        void quitter() {
            DelegatedSession s = ouverte(DelegationScope.READ);
            s.closeByDelegate(ACCOUNT, NOW);
            assertThat(s.endedAt()).isEqualTo(NOW);
            assertThat(s.endedBy()).isEqualTo(ACCOUNT);
            assertThat(s.endReason()).isEqualTo(SessionEndReason.CLOSED_BY_DELEGATE);
            assertThat(s.statusAt(NOW)).isEqualTo(SessionStatus.CLOSED);
            assertThatThrownBy(() -> s.closeByDelegate(ACCOUNT, NOW))
                    .isInstanceOf(DelegatedSessionEndedException.class);
        }

        @Test
        @DisplayName("la session d'un autre est introuvable pour qui veut la quitter")
        void quitter_celle_d_un_autre() {
            assertThatThrownBy(() -> ouverte(DelegationScope.READ).closeByDelegate(UUID.randomUUID(), NOW))
                    .isInstanceOf(DelegatedSessionNotFoundException.class);
        }

        @Test
        @DisplayName("le client reprend une session ouverte chez lui")
        void reprendre() {
            UUID admin = UUID.randomUUID();
            DelegatedSession s = ouverte(DelegationScope.INTERVENE);
            s.revokeByCustomer(TENANT, admin, NOW);
            assertThat(s.endedBy()).isEqualTo(admin);
            assertThat(s.statusAt(NOW)).isEqualTo(SessionStatus.REVOKED);
            assertThat(s.isLiveAt(NOW)).isFalse();
        }

        @Test
        @DisplayName("un client ne reprend pas la session d'un autre : introuvable")
        void reprendre_chez_un_autre() {
            assertThatThrownBy(() -> ouverte(DelegationScope.READ)
                    .revokeByCustomer(UUID.randomUUID(), UUID.randomUUID(), NOW))
                    .isInstanceOf(DelegatedSessionNotFoundException.class);
        }

        @Test
        @DisplayName("une session échue ne se reprend pas")
        void reprendre_une_echue() {
            DelegatedSession s = ouverte(DelegationScope.READ);
            assertThatThrownBy(() -> s.revokeByCustomer(TENANT, UUID.randomUUID(), s.expiresAt()))
                    .isInstanceOf(DelegatedSessionEndedException.class);
        }
    }

    @Nested
    @DisplayName("la relecture")
    class Relecture {

        @Test
        @DisplayName("une fin sans motif est refusée, et réciproquement")
        void fin_et_motif() {
            AccessGrant g = grant(DelegationScope.READ, null);
            assertThatThrownBy(() -> DelegatedSession.restore(SESSION, g, NOW, NOW.plusSeconds(60),
                    NOW, null, null)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> DelegatedSession.restore(SESSION, g, NOW, NOW.plusSeconds(60),
                    null, null, SessionEndReason.CLOSED_BY_DELEGATE))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("une session relue garde ses valeurs")
        void relue() {
            AccessGrant g = grant(DelegationScope.INTERVENE, null);
            DelegatedSession s = DelegatedSession.restore(SESSION, g, NOW, NOW.plusSeconds(60),
                    NOW.plusSeconds(10), ACCOUNT, SessionEndReason.CLOSED_BY_DELEGATE);
            assertThat(s.id()).isEqualTo(SESSION);
            assertThat(s.tenantId()).isEqualTo(TENANT);
            assertThat(s.accountId()).isEqualTo(ACCOUNT);
            assertThat(s.engagementId()).isEqualTo(g.engagementId());
            assertThat(s.scope()).isEqualTo(DelegationScope.INTERVENE);
            assertThat(s.grant()).isEqualTo(g);
            assertThat(s.belongsToTenant(TENANT)).isTrue();
            assertThat(s.belongsToTenant(UUID.randomUUID())).isFalse();
        }
    }

    @Nested
    @DisplayName("la portée")
    class Portee {

        @Test
        @DisplayName("chaque portée a son rôle métier, jamais un rôle d'administration")
        void roles() {
            assertThat(DelegationScope.READ.businessRole()).isEqualTo("auditor");
            assertThat(DelegationScope.INTERVENE.businessRole()).isEqualTo("quality_manager");
            assertThat(DelegationScope.READ.permitsWrite()).isFalse();
            assertThat(DelegationScope.INTERVENE.permitsWrite()).isTrue();
        }

        @Test
        @DisplayName("un accès sans compte ni portée n'existe pas")
        void grant_complet() {
            assertThatThrownBy(() -> new AccessGrant(UUID.randomUUID(), TENANT, null, UUID.randomUUID(),
                    null, DelegateKind.PARTNER, UUID.randomUUID(), null, null, DelegationScope.READ, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Test
    @DisplayName("un refus sans client connu ne nomme pas de client")
    void refus_sans_client() {
        assertThat(new DelegationRefusedException("non").tenantId()).isEmpty();
        assertThat(new DelegationUnavailableException("x")).hasMessage("x");
    }
}
