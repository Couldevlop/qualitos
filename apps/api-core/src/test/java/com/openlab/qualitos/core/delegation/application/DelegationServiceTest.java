package com.openlab.qualitos.core.delegation.application;

import com.openlab.qualitos.core.delegation.application.DelegationPorts.DelegationAudit;
import com.openlab.qualitos.core.delegation.application.DelegationPorts.DelegationClaims;
import com.openlab.qualitos.core.delegation.application.DelegationPorts.DelegationTokens;
import com.openlab.qualitos.core.delegation.application.DelegationPorts.PartnerAccess;
import com.openlab.qualitos.core.delegation.application.DelegationViews.Introspection;
import com.openlab.qualitos.core.delegation.application.DelegationViews.OpenedSession;
import com.openlab.qualitos.core.delegation.application.DelegationViews.ResolvedDelegation;
import com.openlab.qualitos.core.delegation.application.DelegationViews.SessionView;
import com.openlab.qualitos.core.delegation.domain.AccessGrant;
import com.openlab.qualitos.core.delegation.domain.DelegateKind;
import com.openlab.qualitos.core.delegation.domain.DelegatedSession;
import com.openlab.qualitos.core.delegation.domain.DelegatedSessionNotFoundException;
import com.openlab.qualitos.core.delegation.domain.DelegatedSessionRepository;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.core.delegation.domain.DelegationScope;
import com.openlab.qualitos.core.delegation.domain.DelegationUnavailableException;
import com.openlab.qualitos.core.delegation.domain.SessionStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Le service de délégation, ports simulés (ADR 0158). */
class DelegationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-00000000a001");
    private static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    private static final UUID ACCOUNT = UUID.fromString("00000000-0000-0000-0000-00000000b001");
    private static final UUID ENGAGEMENT = UUID.fromString("00000000-0000-0000-0000-00000000e001");

    private final Map<UUID, DelegatedSession> base = new HashMap<>();
    private DelegatedSessionRepository sessions;
    private PartnerAccess access;
    private DelegationTokens tokens;
    private DelegationAudit audit;
    private DelegationService service;

    @BeforeEach
    void setUp() {
        sessions = new DelegatedSessionRepository() {
            @Override
            public DelegatedSession save(DelegatedSession s) {
                base.put(s.id(), s);
                return s;
            }

            @Override
            public Optional<DelegatedSession> findById(UUID id) {
                return Optional.ofNullable(base.get(id));
            }

            @Override
            public List<DelegatedSession> findByTenant(UUID tenantId) {
                return base.values().stream().filter(s -> s.belongsToTenant(tenantId)).toList();
            }

            @Override
            public List<DelegatedSession> findLiveByAccount(UUID accountId, Instant now) {
                return base.values().stream()
                        .filter(s -> s.accountId().equals(accountId) && s.isLiveAt(now)).toList();
            }
        };
        access = mock(PartnerAccess.class);
        tokens = mock(DelegationTokens.class);
        audit = mock(DelegationAudit.class);
        service = new DelegationService(sessions, access, tokens, audit,
                Clock.fixed(NOW, ZoneOffset.UTC), () -> SESSION);
    }

    private static AccessGrant grant(DelegationScope scope) {
        return new AccessGrant(ENGAGEMENT, TENANT, "Client SA",
                UUID.fromString("00000000-0000-0000-0000-00000000f001"), "Cabinet Alpha",
                DelegateKind.PARTNER, UUID.fromString("00000000-0000-0000-0000-00000000d001"),
                ACCOUNT, "Jeanne Martin", scope, LocalDate.of(2027, 1, 31));
    }

    private OpenedSession ouvrir(DelegationScope scope) {
        when(access.grantFor(ACCOUNT, ENGAGEMENT)).thenReturn(grant(scope));
        when(tokens.issue(any())).thenReturn("jeton");
        return service.open(ACCOUNT, ENGAGEMENT);
    }

    private void jetonValide() {
        when(tokens.verify("jeton")).thenReturn(new DelegationClaims(SESSION, ACCOUNT, TENANT,
                DelegationScope.READ, NOW.plusSeconds(3600)));
    }

    // ---------- ouvrir ----------

    @Test
    @DisplayName("ouvrir : l'accès vient de l'accord, la session est enregistrée, consignée, et son jeton rendu")
    void ouvrir() {
        OpenedSession ouverte = ouvrir(DelegationScope.READ);

        assertThat(ouverte.token()).isEqualTo("jeton");
        assertThat(ouverte.session().tenantId()).isEqualTo(TENANT);
        assertThat(ouverte.session().consultantName()).isEqualTo("Jeanne Martin");
        assertThat(ouverte.session().status()).isEqualTo(SessionStatus.OPEN);
        assertThat(base).containsKey(SESSION);
        verify(audit).opened(base.get(SESSION));
    }

    @Test
    @DisplayName("ouvrir sans compte est refusé avant toute vérification")
    void ouvrir_sans_compte() {
        assertThatThrownBy(() -> service.open(null, ENGAGEMENT))
                .isInstanceOf(DelegationRefusedException.class);
        verify(access, never()).grantFor(any(), any());
    }

    @Test
    @DisplayName("ouvrir sur un accord qui n'ouvre rien : refusé, rien n'est écrit")
    void ouvrir_refuse() {
        when(access.grantFor(ACCOUNT, ENGAGEMENT)).thenThrow(new DelegationRefusedException("non"));
        assertThatThrownBy(() -> service.open(ACCOUNT, ENGAGEMENT))
                .isInstanceOf(DelegationRefusedException.class);
        assertThat(base).isEmpty();
        verify(audit, never()).opened(any());
    }

    // ---------- lister, quitter, reprendre ----------

    @Test
    @DisplayName("le consultant voit ses sessions ouvertes, le client toutes les siennes")
    void lister() {
        ouvrir(DelegationScope.READ);
        assertThat(service.liveSessionsOf(ACCOUNT)).hasSize(1);
        assertThat(service.liveSessionsOf(null)).isEmpty();
        assertThat(service.sessionsOf(TENANT)).extracting(SessionView::id).containsExactly(SESSION);
        assertThat(service.sessionsOf(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("quitter : la session se ferme et la fin est consignée")
    void quitter() {
        ouvrir(DelegationScope.READ);
        SessionView vue = service.close(ACCOUNT, SESSION);
        assertThat(vue.status()).isEqualTo(SessionStatus.CLOSED);
        verify(audit).closed(any());
    }

    @Test
    @DisplayName("quitter une session inconnue : introuvable")
    void quitter_inconnue() {
        assertThatThrownBy(() -> service.close(ACCOUNT, UUID.randomUUID()))
                .isInstanceOf(DelegatedSessionNotFoundException.class);
    }

    @Test
    @DisplayName("reprendre : le client ferme la session, la reprise est consignée")
    void reprendre() {
        ouvrir(DelegationScope.INTERVENE);
        UUID admin = UUID.randomUUID();
        SessionView vue = service.revoke(TENANT, SESSION, admin);
        assertThat(vue.status()).isEqualTo(SessionStatus.REVOKED);
        verify(audit).revoked(any());
    }

    @Test
    @DisplayName("reprendre la session d'un autre client : introuvable")
    void reprendre_ailleurs() {
        ouvrir(DelegationScope.READ);
        assertThatThrownBy(() -> service.revoke(UUID.randomUUID(), SESSION, UUID.randomUUID()))
                .isInstanceOf(DelegatedSessionNotFoundException.class);
        assertThatThrownBy(() -> service.revoke(TENANT, UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(DelegatedSessionNotFoundException.class);
    }

    // ---------- à chaque requête ----------

    @Test
    @DisplayName("une requête admise rend le client, l'acteur réel et le rôle de la portée")
    void admettre() {
        ouvrir(DelegationScope.READ);
        jetonValide();
        when(access.recheck(ACCOUNT, TENANT, false)).thenReturn(ENGAGEMENT);

        ResolvedDelegation r = service.resolve(ACCOUNT, " jeton ", false);

        assertThat(r.tenantId()).isEqualTo(TENANT);
        assertThat(r.accountId()).isEqualTo(ACCOUNT);
        assertThat(r.firmName()).isEqualTo("Cabinet Alpha");
        assertThat(r.businessRole()).isEqualTo("auditor");
        assertThat(r.engagementId()).isEqualTo(ENGAGEMENT);
    }

    @Test
    @DisplayName("sans compte ou sans jeton : refusé sans rien vérifier d'autre")
    void sans_compte_ni_jeton() {
        assertThatThrownBy(() -> service.resolve(null, "jeton", false))
                .isInstanceOf(DelegationRefusedException.class);
        assertThatThrownBy(() -> service.resolve(ACCOUNT, " ", false))
                .isInstanceOf(DelegationRefusedException.class);
        assertThatThrownBy(() -> service.resolve(ACCOUNT, null, false))
                .isInstanceOf(DelegationRefusedException.class);
        verify(tokens, never()).verify(anyString());
    }

    @Test
    @DisplayName("une session inconnue, ou d'un autre client que le jeton : refusée, au nom du client du jeton")
    void session_inconnue() {
        jetonValide();
        assertThatThrownBy(() -> service.resolve(ACCOUNT, "jeton", false))
                .isInstanceOf(DelegationRefusedException.class)
                .satisfies(e -> assertThat(((DelegationRefusedException) e).tenantId()).contains(TENANT));
    }

    @Test
    @DisplayName("l'accord repris : le refus du domaine partenaire remonte, avec le client")
    void accord_repris() {
        ouvrir(DelegationScope.READ);
        jetonValide();
        when(access.recheck(ACCOUNT, TENANT, false))
                .thenThrow(new DelegationRefusedException("Votre cabinet est suspendu."));

        assertThatThrownBy(() -> service.resolve(ACCOUNT, "jeton", false))
                .isInstanceOf(DelegationRefusedException.class)
                .hasMessage("Votre cabinet est suspendu.")
                .satisfies(e -> assertThat(((DelegationRefusedException) e).tenantId()).contains(TENANT));
    }

    @Test
    @DisplayName("un accord repris puis ré-accordé ne ressuscite pas l'ancienne session")
    void accord_reaccorde() {
        ouvrir(DelegationScope.READ);
        jetonValide();
        when(access.recheck(ACCOUNT, TENANT, false)).thenReturn(UUID.randomUUID());

        assertThatThrownBy(() -> service.resolve(ACCOUNT, "jeton", false))
                .isInstanceOf(DelegationRefusedException.class)
                .hasMessageContaining("repris");
    }

    @Test
    @DisplayName("une session reprise : la requête suivante est refusée, sans consulter l'accord")
    void session_reprise() {
        ouvrir(DelegationScope.READ);
        service.revoke(TENANT, SESSION, UUID.randomUUID());
        jetonValide();

        assertThatThrownBy(() -> service.resolve(ACCOUNT, "jeton", false))
                .isInstanceOf(DelegationRefusedException.class);
        verify(access, never()).recheck(any(), any(), anyBoolean());
    }

    @Test
    @DisplayName("introspecter : actif, ou inactif avec la raison et le client")
    void introspecter() {
        ouvrir(DelegationScope.READ);
        jetonValide();
        when(access.recheck(ACCOUNT, TENANT, false)).thenReturn(ENGAGEMENT);

        Introspection actif = service.introspect(ACCOUNT, "jeton", false);
        assertThat(actif.active()).isTrue();
        assertThat(actif.tenantId()).isEqualTo(TENANT);
        assertThat(actif.delegation()).isNotNull();

        Introspection ecriture = service.introspect(ACCOUNT, "jeton", true);
        assertThat(ecriture.active()).isFalse();
        assertThat(ecriture.reason()).contains("lecture");
        assertThat(ecriture.tenantId()).isEqualTo(TENANT);
        assertThat(ecriture.delegation()).isNull();
    }

    @Test
    @DisplayName("un jeton falsifié : inactif, et aucun client n'est désigné")
    void jeton_falsifie() {
        when(tokens.verify("faux")).thenThrow(new DelegationRefusedException("Jeton de délégation falsifié."));
        Introspection r = service.introspect(ACCOUNT, "faux", false);
        assertThat(r.active()).isFalse();
        assertThat(r.tenantId()).isNull();
    }

    @Test
    @DisplayName("sans clé de signature : l'indisponibilité remonte, elle ne devient pas un refus")
    void sans_cle() {
        when(tokens.verify(eq("jeton"))).thenThrow(new DelegationUnavailableException("absente"));
        assertThatThrownBy(() -> service.introspect(ACCOUNT, "jeton", false))
                .isInstanceOf(DelegationUnavailableException.class);
    }
}
