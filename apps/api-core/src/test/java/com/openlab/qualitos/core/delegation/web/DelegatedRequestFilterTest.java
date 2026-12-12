package com.openlab.qualitos.core.delegation.web;

import com.openlab.qualitos.core.delegation.application.DelegationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Les cas que la chaîne complète n'atteint pas : pas d'authentification, pas de service. */
class DelegatedRequestFilterTest {

    @SuppressWarnings("unchecked")
    private final ObjectProvider<DelegationService> provider = mock(ObjectProvider.class);
    private final DelegatedRequestFilter filter = new DelegatedRequestFilter(provider);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static MockHttpServletRequest lectureAnnuaire() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/directory/users");
        req.addHeader(DelegationHeaders.DELEGATION, "jeton");
        return req;
    }

    @Test
    @DisplayName("sans jeton Keycloak authentifié, la requête suit son cours (la chaîne répondra 401)")
    void sans_authentification() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(lectureAnnuaire(), new MockHttpServletResponse(), chain);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    @DisplayName("sans service de délégation : 503, rien ne passe")
    void sans_service() throws Exception {
        Jwt jwt = new Jwt("t", Instant.now(), Instant.now().plusSeconds(60), Map.of("alg", "RS256"),
                Map.of("sub", "00000000-0000-0000-0000-00000000b001"));
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        when(provider.getIfAvailable()).thenReturn(null);
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(lectureAnnuaire(), response, chain);

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    @DisplayName("le détail d'un refus reste du JSON valide, quels que soient ses caractères")
    void echappement() {
        assertThat(DelegatedRequestFilter.escape("a\"b\\c\nd\re\tf\u0001"))
                .isEqualTo("a\\\"b\\\\c\\nd\\re\\tf\\u0001");
    }

    @Test
    @DisplayName("une adresse encodée, à paramètre de chemin ou à segment relatif n'est pas canonique")
    void adresse_canonique() {
        for (String brute : List.of("/api/v1/directory%2Fusers", "/api/v1/directory/%2e%2e/users",
                "/api/v1/directory;jsessionid=1/users", "/api/v1/directory//users", "/api/v1/directory/./users",
                "/api/v1/directory/../users", "/api/v1/directory/.", "/api/v1/directory/..",
                "/api/v1/directory\\users")) {
            assertThat(DelegatedRequestFilter.isNonCanonical(brute)).as(brute).isTrue();
        }
        assertThat(DelegatedRequestFilter.isNonCanonical("/api/v1/directory/users")).isFalse();
        assertThat(DelegatedRequestFilter.isNonCanonical("")).isFalse();
        assertThat(DelegatedRequestFilter.isNonCanonical(null)).isFalse();
    }

    @Test
    @DisplayName("une adresse non canonique est refusée avant toute résolution, même vers la console")
    void non_canonique_refusee() throws Exception {
        DelegationService service = mock(DelegationService.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<DelegationService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(service);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/partner/..;/partner-access/sessions");
        request.addHeader(DelegationHeaders.DELEGATION, "jeton");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        new DelegatedRequestFilter(provider).doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(chain.getRequest()).isNull();
        org.mockito.Mockito.verifyNoInteractions(service);
    }

    @Test
    @DisplayName("la barrière de la chaîne d'autorisation : une requête déléguée hors de la lecture de l'annuaire")
    void barriere_spring() {
        org.springframework.security.web.util.matcher.RequestMatcher hors =
                DelegatedRequestFilter.outsideDelegatedSurface();

        MockHttpServletRequest lecture = new MockHttpServletRequest("GET", "/api/v1/directory/users");
        lecture.setAttribute(DelegatedRequestFilter.DELEGATED_ATTRIBUTE, Boolean.TRUE);
        assertThat(hors.matches(lecture)).isFalse();

        MockHttpServletRequest ecriture = new MockHttpServletRequest("POST", "/api/v1/directory/users");
        ecriture.setAttribute(DelegatedRequestFilter.DELEGATED_ATTRIBUTE, Boolean.TRUE);
        assertThat(hors.matches(ecriture)).isTrue();

        MockHttpServletRequest administration = new MockHttpServletRequest("GET", "/api/v1/users");
        administration.setAttribute(DelegatedRequestFilter.DELEGATED_ATTRIBUTE, Boolean.TRUE);
        assertThat(hors.matches(administration)).isTrue();

        // Un membre du client garde ses propres règles.
        assertThat(hors.matches(new MockHttpServletRequest("GET", "/api/v1/users"))).isFalse();
    }
}
