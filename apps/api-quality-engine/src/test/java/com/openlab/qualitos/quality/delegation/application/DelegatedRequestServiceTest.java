package com.openlab.qualitos.quality.delegation.application;

import com.openlab.qualitos.quality.delegation.application.DelegationPorts.DelegationAudit;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.Introspection;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.Introspector;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.RequestFacts;
import com.openlab.qualitos.quality.delegation.domain.DelegatedPrincipal;
import com.openlab.qualitos.quality.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.quality.delegation.domain.DelegationScope;
import com.openlab.qualitos.quality.delegation.domain.DelegationUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Admettre puis consigner une requête déléguée, ports simulés (ADR 0158 §4-6). */
class DelegatedRequestServiceTest {

    private static final UUID ACCOUNT = UUID.fromString("00000000-0000-0000-0000-00000000b001");
    private static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    private static final RequestFacts LIRE = new RequestFacts("GET", "/api/v1/nc", "10.0.0.1", "ua");
    private static final RequestFacts ECRIRE = new RequestFacts("POST", "/api/v1/nc", "10.0.0.1", "ua");

    private Introspector introspector;
    private DelegationAudit audit;
    private DelegatedRequestService service;

    @BeforeEach
    void setUp() {
        introspector = mock(Introspector.class);
        audit = mock(DelegationAudit.class);
        service = new DelegatedRequestService(introspector, audit);
    }

    private static DelegatedPrincipal principal(UUID account, DelegationScope scope) {
        return new DelegatedPrincipal(UUID.randomUUID(), TENANT, account, "Jeanne", UUID.randomUUID(), "Alpha",
                "PARTNER", UUID.randomUUID(), scope, Instant.parse("2026-12-11T17:00:00Z"));
    }

    @Test
    @DisplayName("une lecture admise : la portée demandée est la lecture, rien n'est consigné avant la fin")
    void lecture_admise() {
        DelegatedPrincipal p = principal(ACCOUNT, DelegationScope.READ);
        when(introspector.introspect("kc", "d", false)).thenReturn(new Introspection(true, null, TENANT, p));

        assertThat(service.admit(ACCOUNT, "kc", "d", LIRE)).isSameAs(p);
        verify(audit, never()).refused(any(), any(), any(), any(), any());

        service.served(p, LIRE, 200);
        verify(audit).served(p, LIRE, 200);
    }

    @Test
    @DisplayName("une écriture demande à api-core la portée d'écriture")
    void ecriture_demandee() {
        DelegatedPrincipal p = principal(ACCOUNT, DelegationScope.INTERVENE);
        when(introspector.introspect("kc", "d", true)).thenReturn(new Introspection(true, null, TENANT, p));
        assertThat(service.admit(ACCOUNT, "kc", "d", ECRIRE)).isSameAs(p);
    }

    @Test
    @DisplayName("api-core refuse en connaissant le client : le refus est consigné chez lui, avec sa raison")
    void refus_consigne() {
        when(introspector.introspect("kc", "d", false))
                .thenReturn(new Introspection(false, "Le client a repris cette session.", TENANT, null));

        assertThatThrownBy(() -> service.admit(ACCOUNT, "kc", "d", LIRE))
                .isInstanceOf(DelegationRefusedException.class)
                .hasMessage("Le client a repris cette session.");
        verify(audit).refused(eq(TENANT), eq(ACCOUNT), isNull(), eq(LIRE), eq("Le client a repris cette session."));
    }

    @Test
    @DisplayName("un jeton falsifié : aucun client sûr, donc aucune écriture dans une piste")
    void refus_sans_client() {
        when(introspector.introspect("kc", "d", false)).thenReturn(new Introspection(false, null, null, null));
        assertThatThrownBy(() -> service.admit(ACCOUNT, "kc", "d", LIRE))
                .isInstanceOf(DelegationRefusedException.class)
                .hasMessage("Session déléguée refusée.");
        verify(audit, never()).refused(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("une réponse active qui nommerait un autre compte n'est pas crue")
    void autre_compte() {
        when(introspector.introspect("kc", "d", false))
                .thenReturn(new Introspection(true, null, TENANT, principal(UUID.randomUUID(), DelegationScope.READ)));
        assertThatThrownBy(() -> service.admit(ACCOUNT, "kc", "d", LIRE))
                .isInstanceOf(DelegationRefusedException.class);
        verify(audit).refused(eq(TENANT), eq(ACCOUNT), any(), eq(LIRE), contains("n'appartient pas"));
    }

    @Test
    @DisplayName("une surface fermée est refusée et consignée, même admise par api-core")
    void surface_fermee() {
        RequestFacts cles = new RequestFacts("GET", "/api/v1/api-keys", null, null);
        DelegatedPrincipal p = principal(ACCOUNT, DelegationScope.INTERVENE);
        when(introspector.introspect("kc", "d", false)).thenReturn(new Introspection(true, null, TENANT, p));

        assertThatThrownBy(() -> service.admit(ACCOUNT, "kc", "d", cles))
                .isInstanceOf(DelegationRefusedException.class);
        verify(audit).refused(eq(TENANT), eq(ACCOUNT), eq(p), eq(cles), contains("pas ouverte"));
    }

    @Test
    @DisplayName("api-core injoignable : l'indisponibilité remonte, rien n'est admis ni consigné")
    void injoignable() {
        when(introspector.introspect("kc", "d", false)).thenThrow(new DelegationUnavailableException("muet"));
        assertThatThrownBy(() -> service.admit(ACCOUNT, "kc", "d", LIRE))
                .isInstanceOf(DelegationUnavailableException.class);
        verify(audit, never()).served(any(), any(), anyInt());
    }
}
