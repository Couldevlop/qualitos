package com.openlab.qualitos.quality.delegation.web;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.delegation.application.DelegatedRequestService;
import com.openlab.qualitos.quality.delegation.domain.DelegatedPrincipal;
import com.openlab.qualitos.quality.delegation.domain.DelegationScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Les cas de la porte que la chaîne complète n'atteint pas. */
class DelegatedSessionFilterTest {

    private static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-00000000c001");

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DelegatedRequestService> provider(DelegatedRequestService service) {
        ObjectProvider<DelegatedRequestService> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(service);
        return p;
    }

    private static void connecte(String sub) {
        Jwt jwt = Jwt.withTokenValue("kc").header("alg", "RS256").subject(sub).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, java.util.List.of()));
    }

    private static MockHttpServletRequest delegue() {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", "/api/v1/nc");
        r.addHeader(DelegatedSessionFilter.DELEGATION_HEADER, "d");
        return r;
    }

    @Test
    @DisplayName("sans service de délégation dans le contexte : 503, rien ne passe")
    void sans_service() throws Exception {
        connecte(UUID.randomUUID().toString());
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        new DelegatedSessionFilter(provider(null)).doFilter(delegue(), response, chain);

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    @DisplayName("une authentification qui n'est pas un jeton Keycloak laisse la chaîne répondre")
    void pas_un_jeton() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("x", "y"));
        DelegatedRequestService service = mock(DelegatedRequestService.class);
        MockFilterChain chain = new MockFilterChain();

        new DelegatedSessionFilter(provider(service)).doFilter(delegue(), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
        org.mockito.Mockito.verifyNoInteractions(service);
    }

    @Test
    @DisplayName("un sub qui n'est pas un identifiant est transmis vide : api-core ne l'admettra pas")
    void sub_illisible() throws Exception {
        connecte("pas-un-uuid");
        DelegatedRequestService service = mock(DelegatedRequestService.class);
        when(service.admit(isNull(), eq("kc"), eq("d"), any()))
                .thenThrow(new com.openlab.qualitos.quality.delegation.domain.DelegationRefusedException("non"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        new DelegatedSessionFilter(provider(service)).doFilter(delegue(), response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    @DisplayName("une piste qui échoue après coup ne défait pas la requête servie")
    void piste_en_echec() throws Exception {
        UUID compte = UUID.randomUUID();
        connecte(compte.toString());
        DelegatedPrincipal p = new DelegatedPrincipal(UUID.randomUUID(), TENANT, compte, "J", UUID.randomUUID(),
                "A", "PARTNER", UUID.randomUUID(), DelegationScope.READ, Instant.now().plusSeconds(60));
        DelegatedRequestService service = mock(DelegatedRequestService.class);
        when(service.admit(eq(compte), eq("kc"), eq("d"), any())).thenReturn(p);
        doThrow(new IllegalStateException("base")).when(service).served(any(), any(), anyInt());
        MockHttpServletRequest request = delegue();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        new DelegatedSessionFilter(provider(service)).doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(request.getAttribute(DelegatedSessionFilter.DELEGATED_ATTRIBUTE)).isEqualTo(Boolean.TRUE);
        verify(service).served(eq(p), any(), eq(200));
    }
}
