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
}
