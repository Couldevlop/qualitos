package com.openlab.qualitos.quality.externalaccess.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Le filtre qui ferme l'accès d'un auditeur externe à son échéance (ADR 0159). */
class ExternalAccessDeadlineFilterTest {

    private final ExternalAccessDeadlineFilter filtre = new ExternalAccessDeadlineFilter(
            Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), ZoneOffset.UTC));

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static Jwt jeton(List<String> roles, String accessUntil) {
        Jwt.Builder b = Jwt.withTokenValue("t").header("alg", "none").subject("kc-1")
                .claim("realm_access", Map.of("roles", roles));
        if (accessUntil != null) {
            b.claim("access_until", accessUntil);
        }
        return b.build();
    }

    private MockHttpServletResponse passer(Jwt jwt) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        MockHttpServletResponse response = new MockHttpServletResponse();
        filtre.doFilter(new MockHttpServletRequest("GET", "/api/v1/directory"), response, new MockFilterChain());
        return response;
    }

    @Test
    void unAuditeurExterneEchuOuSansEcheanceEstRefuseEn403() throws Exception {
        MockHttpServletResponse echu = passer(jeton(List.of("external_auditor"), "2026-12-12T00:00:00Z"));
        assertThat(echu.getStatus()).isEqualTo(403);
        assertThat(echu.getContentType()).startsWith("application/problem+json");
        assertThat(echu.getContentAsString()).contains("external-access-ended").contains("pris fin");

        MockHttpServletResponse sans = passer(jeton(List.of("external_auditor"), null));
        assertThat(sans.getStatus()).isEqualTo(403);
        assertThat(sans.getContentAsString()).contains("pas de date de fin");
    }

    @Test
    void unAuditeurExterneDansSaPeriodePasse() throws Exception {
        assertThat(passer(jeton(List.of("external_auditor"), "2027-01-01T00:00:00Z")).getStatus()).isEqualTo(200);
    }

    @Test
    void lesAutresJetonsEtLesAppelsSansJetonPassent() throws Exception {
        assertThat(passer(jeton(List.of("auditor"), null)).getStatus()).isEqualTo(200);
        // Sans realm_access lisible : aucun rôle, rien à borner.
        Jwt sansRoles = Jwt.withTokenValue("t").header("alg", "none").subject("kc-2")
                .claim("realm_access", "illisible").build();
        assertThat(passer(sansRoles).getStatus()).isEqualTo(200);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("x", "y", List.of()));
        MockHttpServletResponse autre = new MockHttpServletResponse();
        filtre.doFilter(new MockHttpServletRequest("GET", "/x"), autre, new MockFilterChain());
        assertThat(autre.getStatus()).isEqualTo(200);

        SecurityContextHolder.clearContext();
        MockHttpServletResponse anonyme = new MockHttpServletResponse();
        filtre.doFilter(new MockHttpServletRequest("GET", "/x"), anonyme, new MockFilterChain());
        assertThat(anonyme.getStatus()).isEqualTo(200);
    }

    @Test
    void unJetonNonAuthentifieNEstPasJuge() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jeton(List.of("external_auditor"), null)));
        MockHttpServletResponse response = new MockHttpServletResponse();
        filtre.doFilter(new MockHttpServletRequest("GET", "/x"), response, new MockFilterChain());
        assertThat(response.getStatus()).isEqualTo(200);
    }
}
