package com.openlab.qualitos.quality.dashboards.export.infrastructure;

import com.openlab.qualitos.quality.dashboards.export.application.ReportCoBrandingPort.CoBrandingUnavailableException;
import com.openlab.qualitos.quality.dashboards.export.domain.PartnerCoBranding;
import com.openlab.qualitos.quality.dashboards.export.infrastructure.CoreReportCoBrandingAdapter.DelegatedTokens;
import com.openlab.qualitos.quality.delegation.web.DelegatedSessionFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** La marque de cabinet d'un rapport, demandée à api-core (ADR 0160). */
@DisplayName("Marque du cabinet — lecture auprès d'api-core")
class CoreReportCoBrandingAdapterTest {

    static final String URL = "http://core:8081/api/v1/delegation/report-branding";
    static final Optional<DelegatedTokens> JETONS = Optional.of(new DelegatedTokens("jeton-kc", "jeton-deleg"));

    MockRestServiceServer server;
    RestClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = builder.build();
    }

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("hors session déléguée : aucune marque, et api-core n'est pas dérangé")
    void horsSession() {
        var adapter = new CoreReportCoBrandingAdapter("http://core:8081", client, Optional::empty);
        assertThat(adapter.forCurrentRequest()).isEmpty();
        server.verify();
    }

    @Test
    @DisplayName("propage les deux jetons et lit la marque, logo décodé")
    void marque() {
        String logo = Base64.getEncoder().encodeToString(new byte[]{1, 2, 3});
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer jeton-kc"))
                .andExpect(header("X-Qualitos-Delegation", "jeton-deleg"))
                .andRespond(withSuccess("{\"coBranding\":{\"firmName\":\"Cabinet Alpha\",\"brandColor\":\"#1A3D7C\","
                        + "\"logoContentType\":\"image/png\",\"logoBase64\":\"" + logo + "\"}}",
                        MediaType.APPLICATION_JSON));
        var adapter = new CoreReportCoBrandingAdapter("http://core:8081/", client, () -> JETONS);

        assertThat(adapter.forCurrentRequest())
                .contains(new PartnerCoBranding("Cabinet Alpha", "#1A3D7C", "image/png", new byte[]{1, 2, 3}));
        server.verify();
    }

    @Test
    @DisplayName("le client n'a rien accepté : aucune marque")
    void aucune() {
        server.expect(requestTo(URL)).andRespond(withSuccess("{\"coBranding\":null}", MediaType.APPLICATION_JSON));
        assertThat(new CoreReportCoBrandingAdapter("http://core:8081", client, () -> JETONS).forCurrentRequest())
                .isEmpty();
    }

    @Test
    @DisplayName("api-core refuse, se tait ou répond mal : le rapport n'est pas produit")
    void echecFerme() {
        var adapter = new CoreReportCoBrandingAdapter("http://core:8081", client, () -> JETONS);

        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.FORBIDDEN));
        assertThatThrownBy(adapter::forCurrentRequest).isInstanceOf(CoBrandingUnavailableException.class);
        server.reset();

        server.expect(requestTo(URL)).andRespond(withSuccess("{\"coBranding\":{\"firmName\":\" \"}}",
                MediaType.APPLICATION_JSON));
        assertThatThrownBy(adapter::forCurrentRequest).hasMessageContaining("sans nom");
        server.reset();

        server.expect(requestTo(URL)).andRespond(withSuccess("{\"coBranding\":{\"firmName\":\"A\","
                + "\"logoContentType\":\"image/png\",\"logoBase64\":\"%%%\"}}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(adapter::forCurrentRequest).hasMessageContaining("illisible");
        server.reset();

        server.expect(requestTo(URL)).andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        assertThatThrownBy(adapter::forCurrentRequest).hasMessageContaining("vide");

        assertThatThrownBy(() -> new CoreReportCoBrandingAdapter(" ", client, () -> JETONS).forCurrentRequest())
                .isInstanceOf(CoBrandingUnavailableException.class).hasMessageContaining("base-url");
        assertThatThrownBy(() -> new CoreReportCoBrandingAdapter(null, client, () -> JETONS).forCurrentRequest())
                .isInstanceOf(CoBrandingUnavailableException.class);
    }

    @Nested
    @DisplayName("la requête en cours")
    class RequeteEnCours {

        MockHttpServletRequest requete = new MockHttpServletRequest();

        void jwt() {
            Jwt jwt = new Jwt("jeton-kc", Instant.now(), Instant.now().plusSeconds(60),
                    Map.of("alg", "RS256"), Map.of("sub", "x"));
            SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        }

        @Test
        @DisplayName("admise comme déléguée par le filtre : les deux jetons")
        void deleguee() {
            requete.setAttribute(DelegatedSessionFilter.DELEGATED_ATTRIBUTE, Boolean.TRUE);
            requete.addHeader("X-Qualitos-Delegation", " jeton-deleg ");
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(requete));
            jwt();
            assertThat(CoreReportCoBrandingAdapter.fromCurrentRequest())
                    .contains(new DelegatedTokens("jeton-kc", "jeton-deleg"));
        }

        @Test
        @DisplayName("l'en-tête seul ne suffit pas : c'est la marque du filtre qui fait foi")
        void enTeteSeul() {
            requete.addHeader("X-Qualitos-Delegation", "jeton-deleg");
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(requete));
            jwt();
            assertThat(CoreReportCoBrandingAdapter.fromCurrentRequest()).isEmpty();
        }

        @Test
        @DisplayName("sans requête, sans jeton de délégation, ou sans jeton Keycloak : rien")
        void rien() {
            assertThat(CoreReportCoBrandingAdapter.fromCurrentRequest()).isEmpty();

            requete.setAttribute(DelegatedSessionFilter.DELEGATED_ATTRIBUTE, Boolean.TRUE);
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(requete));
            jwt();
            assertThat(CoreReportCoBrandingAdapter.fromCurrentRequest()).isEmpty();

            requete.addHeader("X-Qualitos-Delegation", "jeton-deleg");
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken("x", "y", List.of()));
            assertThat(CoreReportCoBrandingAdapter.fromCurrentRequest()).isEmpty();
        }

        @Test
        @DisplayName("le constructeur de production lit la requête en cours")
        void production() {
            assertThat(new CoreReportCoBrandingAdapter("http://core:8081", client).forCurrentRequest()).isEmpty();
        }
    }
}
