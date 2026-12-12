package com.openlab.qualitos.core.delegation.web;

import com.openlab.qualitos.core.common.GlobalExceptionHandler;
import com.openlab.qualitos.core.config.SecurityConfig;
import com.openlab.qualitos.core.delegation.application.DelegationService;
import com.openlab.qualitos.core.delegation.application.DelegationViews.Introspection;
import com.openlab.qualitos.core.delegation.application.DelegationViews.OpenedSession;
import com.openlab.qualitos.core.delegation.application.DelegationViews.ResolvedDelegation;
import com.openlab.qualitos.core.delegation.application.DelegationViews.SessionView;
import com.openlab.qualitos.core.delegation.domain.DelegateKind;
import com.openlab.qualitos.core.delegation.domain.DelegatedSessionEndedException;
import com.openlab.qualitos.core.delegation.domain.DelegatedSessionNotFoundException;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.core.delegation.domain.DelegationScope;
import com.openlab.qualitos.core.delegation.domain.DelegationUnavailableException;
import com.openlab.qualitos.core.delegation.domain.SessionStatus;
import com.openlab.qualitos.core.directory.DirectoryController;
import com.openlab.qualitos.core.directory.DirectoryDto;
import com.openlab.qualitos.core.directory.DirectoryService;
import com.openlab.qualitos.core.security.TenantContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La délégation vue de l'extérieur d'{@code api-core} : les trois surfaces, et
 * ce qu'une requête déléguée peut et ne peut pas atteindre (ADR 0158 §5).
 */
@WebMvcTest({PartnerSessionController.class, TenantDelegationController.class,
        DelegationIntrospectionController.class, DirectoryController.class})
@Import({SecurityConfig.class, GlobalExceptionHandler.class, DelegationExceptionHandler.class})
@DisplayName("Session déléguée — surfaces web d'api-core")
class DelegationWebTest {

    private static final UUID ACCOUNT = UUID.fromString("00000000-0000-0000-0000-00000000b001");
    private static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-00000000a001");
    private static final UUID ENGAGEMENT = UUID.fromString("00000000-0000-0000-0000-00000000e001");
    private static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DelegationService service;

    @MockitoBean
    private DirectoryService directory;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    /** Un jeton Keycloak, décodé par le décodeur simulé comme le ferait la vraie chaîne. */
    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder req, UUID sub, UUID tenant,
                                             String... roles) {
        String valeur = "jeton-" + sub + "-" + tenant + "-" + String.join("-", roles);
        Map<String, Object> claims = new HashMap<>();
        claims.put("sub", sub.toString());
        claims.put("realm_access", Map.of("roles", List.of(roles)));
        if (tenant != null) {
            claims.put("tenant_id", tenant.toString());
        }
        given(jwtDecoder.decode(valeur)).willReturn(new Jwt(valeur, NOW, NOW.plusSeconds(3600),
                Map.of("alg", "RS256"), claims));
        return req.header("Authorization", "Bearer " + valeur);
    }

    private static SessionView vue(SessionStatus status) {
        return new SessionView(SESSION, TENANT, "Client SA", ENGAGEMENT, UUID.randomUUID(), "Cabinet Alpha",
                DelegateKind.PARTNER, "Jeanne Martin", DelegationScope.READ, NOW, NOW.plusSeconds(3600),
                null, null, status);
    }

    private static ResolvedDelegation resolue(DelegationScope scope) {
        return new ResolvedDelegation(SESSION, TENANT, ACCOUNT, "Jeanne Martin", UUID.randomUUID(),
                "Cabinet Alpha", DelegateKind.PARTNER, ENGAGEMENT, scope, NOW.plusSeconds(3600));
    }

    @Nested
    @DisplayName("le consultant")
    class Consultant {

        @Test
        @DisplayName("ouvre une session sur un accord : 201, le jeton et la session")
        void ouvre() throws Exception {
            given(service.open(ACCOUNT, ENGAGEMENT))
                    .willReturn(new OpenedSession(vue(SessionStatus.OPEN), "jeton-delegation"));

            mvc.perform(as(post("/api/v1/partner/portfolio/{id}/sessions", ENGAGEMENT), ACCOUNT, null,
                            "consultant"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.token").value("jeton-delegation"))
                    .andExpect(jsonPath("$.session.tenantId").value(TENANT.toString()))
                    .andExpect(jsonPath("$.session.consultantName").value("Jeanne Martin"));
        }

        @Test
        @DisplayName("un compte sans le rôle consultant n'ouvre rien")
        void pas_consultant() throws Exception {
            mvc.perform(as(post("/api/v1/partner/portfolio/{id}/sessions", ENGAGEMENT), ACCOUNT, TENANT,
                            "quality_manager"))
                    .andExpect(status().isForbidden());
            verify(service, never()).open(any(), any());
        }

        @Test
        @DisplayName("un accord qui n'ouvre rien : 403 avec la raison")
        void refuse() throws Exception {
            given(service.open(ACCOUNT, ENGAGEMENT))
                    .willThrow(new DelegationRefusedException("Votre cabinet est suspendu."));
            mvc.perform(as(post("/api/v1/partner/portfolio/{id}/sessions", ENGAGEMENT), ACCOUNT, null,
                            "consultant"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.detail").value("Votre cabinet est suspendu."));
        }

        @Test
        @DisplayName("sans clé de délégation : 503")
        void indisponible() throws Exception {
            given(service.open(ACCOUNT, ENGAGEMENT)).willThrow(new DelegationUnavailableException("absente"));
            mvc.perform(as(post("/api/v1/partner/portfolio/{id}/sessions", ENGAGEMENT), ACCOUNT, null,
                            "consultant"))
                    .andExpect(status().isServiceUnavailable());
        }

        @Test
        @DisplayName("liste ses sessions ouvertes et quitte l'une d'elles")
        void liste_et_quitte() throws Exception {
            given(service.liveSessionsOf(ACCOUNT)).willReturn(List.of(vue(SessionStatus.OPEN)));
            given(service.close(ACCOUNT, SESSION)).willReturn(vue(SessionStatus.CLOSED));

            mvc.perform(as(get("/api/v1/partner/portfolio/sessions"), ACCOUNT, null, "consultant"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value(SESSION.toString()));
            mvc.perform(as(post("/api/v1/partner/portfolio/sessions/{id}/end", SESSION), ACCOUNT, null,
                            "consultant"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CLOSED"));
        }

        @Test
        @DisplayName("quitter une session déjà terminée : 409 ; une session inconnue : 404")
        void quitter_erreurs() throws Exception {
            given(service.close(ACCOUNT, SESSION)).willThrow(new DelegatedSessionEndedException(SESSION));
            mvc.perform(as(post("/api/v1/partner/portfolio/sessions/{id}/end", SESSION), ACCOUNT, null,
                            "consultant"))
                    .andExpect(status().isConflict());

            UUID autre = UUID.randomUUID();
            given(service.close(ACCOUNT, autre)).willThrow(new DelegatedSessionNotFoundException(autre));
            mvc.perform(as(post("/api/v1/partner/portfolio/sessions/{id}/end", autre), ACCOUNT, null,
                            "consultant"))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("l'administrateur du client")
    class Client {

        private final UUID admin = UUID.fromString("00000000-0000-0000-0000-0000000ad001");

        @Test
        @DisplayName("voit les sessions de SON client, le client venant du jeton")
        void liste() throws Exception {
            given(service.sessionsOf(TENANT)).willReturn(List.of(vue(SessionStatus.OPEN)));
            mvc.perform(as(get("/api/v1/partner-access/sessions"), admin, TENANT, "admin_tenant"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].firmName").value("Cabinet Alpha"));
        }

        @Test
        @DisplayName("reprend une session : l'acteur est celui du jeton")
        void reprend() throws Exception {
            given(service.revoke(TENANT, SESSION, admin)).willReturn(vue(SessionStatus.REVOKED));
            mvc.perform(as(post("/api/v1/partner-access/sessions/{id}/revoke", SESSION), admin, TENANT,
                            "admin_tenant"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("REVOKED"));
        }

        @Test
        @DisplayName("un manager qualité ne reprend rien")
        void pas_admin() throws Exception {
            mvc.perform(as(post("/api/v1/partner-access/sessions/{id}/revoke", SESSION), admin, TENANT,
                            "quality_manager"))
                    .andExpect(status().isForbidden());
            verify(service, never()).revoke(any(), any(), any());
        }

        @Test
        @DisplayName("un jeton d'administrateur sans client : pas de liste")
        void sans_client() throws Exception {
            mvc.perform(as(get("/api/v1/partner-access/sessions"), admin, null, "admin_tenant"))
                    .andExpect(status().is4xxClientError());
            verify(service, never()).sessionsOf(any());
        }
    }

    @Nested
    @DisplayName("l'introspection")
    class Introspecter {

        @Test
        @DisplayName("rejoue la requête du moteur avec le compte du jeton Keycloak et la portée demandée")
        void introspection() throws Exception {
            given(service.introspect(ACCOUNT, "delegation", true))
                    .willReturn(new Introspection(false, "lecture seule", TENANT, null));
            mvc.perform(as(get("/api/v1/delegation/introspect").param("write", "true"), ACCOUNT, null,
                            "consultant")
                            .header(DelegationHeaders.DELEGATION, "delegation"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(false))
                    .andExpect(jsonPath("$.reason").value("lecture seule"))
                    .andExpect(jsonPath("$.tenantId").value(TENANT.toString()));
        }

        @Test
        @DisplayName("sans jeton Keycloak : 401")
        void anonyme() throws Exception {
            mvc.perform(get("/api/v1/delegation/introspect").header(DelegationHeaders.DELEGATION, "d"))
                    .andExpect(status().isUnauthorized());
            verifyNoInteractions(service);
        }
    }

    @Nested
    @DisplayName("une requête déléguée sur api-core")
    class RequeteDeleguee {

        @Test
        @DisplayName("lit l'annuaire du client de la session, avec le rôle de la portée")
        void annuaire() throws Exception {
            given(service.resolve(ACCOUNT, "delegation", false)).willReturn(resolue(DelegationScope.READ));
            AtomicReference<String> clientVu = new AtomicReference<>();
            given(directory.search(any())).willAnswer(i -> {
                clientVu.set(TenantContext.getTenantId());
                return new DirectoryDto.Page(List.of(), 0, 20, 0, 0);
            });

            mvc.perform(as(get("/api/v1/directory/users"), ACCOUNT, null, "consultant")
                            .header(DelegationHeaders.DELEGATION, "delegation"))
                    .andExpect(status().isOk());

            assertThat(clientVu.get()).isEqualTo(TENANT.toString());
        }

        @Test
        @DisplayName("rien d'autre : l'administration du client est fermée, quels que soient les droits")
        void le_reste_est_ferme() throws Exception {
            mvc.perform(as(get("/api/v1/partner-access/sessions"), ACCOUNT, null, "consultant")
                            .header(DelegationHeaders.DELEGATION, "delegation"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.detail", containsString("session déléguée")));
            mvc.perform(as(post("/api/v1/directory/users"), ACCOUNT, null, "consultant")
                            .header(DelegationHeaders.DELEGATION, "delegation"))
                    .andExpect(status().isForbidden());
            verify(service, never()).resolve(any(), anyString(), anyBoolean());
            verify(service, never()).sessionsOf(any());
        }

        @Test
        @DisplayName("un membre d'un client ne présente pas de jeton de délégation")
        void membre() throws Exception {
            mvc.perform(as(get("/api/v1/directory/users"), ACCOUNT, TENANT, "quality_manager")
                            .header(DelegationHeaders.DELEGATION, "delegation"))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(directory);
        }

        @Test
        @DisplayName("une session reprise : 403 avec la raison ; sans clé : 503")
        void refus() throws Exception {
            given(service.resolve(ACCOUNT, "reprise", false))
                    .willThrow(new DelegationRefusedException("Le client a repris cette session."));
            given(service.resolve(ACCOUNT, "sans-cle", false))
                    .willThrow(new DelegationUnavailableException("absente"));

            mvc.perform(as(get("/api/v1/directory/users"), ACCOUNT, null, "consultant")
                            .header(DelegationHeaders.DELEGATION, "reprise"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.detail").value("Le client a repris cette session."));
            mvc.perform(as(get("/api/v1/directory/users"), ACCOUNT, null, "consultant")
                            .header(DelegationHeaders.DELEGATION, "sans-cle"))
                    .andExpect(status().isServiceUnavailable());
            verifyNoInteractions(directory);
        }

        @Test
        @DisplayName("la console du consultant ignore l'en-tête : elle lit son propre jeton")
        void console() throws Exception {
            given(service.liveSessionsOf(ACCOUNT)).willReturn(List.of());
            mvc.perform(as(get("/api/v1/partner/portfolio/sessions"), ACCOUNT, null, "consultant")
                            .header(DelegationHeaders.DELEGATION, "delegation"))
                    .andExpect(status().isOk());
            verify(service, never()).resolve(any(), eq("delegation"), anyBoolean());
        }

        @Test
        @DisplayName("une adresse non canonique ne fait pas passer une requête pour une lecture de l'annuaire")
        void adresses_non_canoniques() throws Exception {
            given(service.resolve(any(), anyString(), anyBoolean())).willReturn(resolue(DelegationScope.READ));
            for (String brute : List.of(
                    "/api/v1/directory/..;/users",
                    "/api/v1/directory/%2e%2e/users",
                    "/api/v1/directory%2Fusers",
                    "/api/v1/directory;x/users",
                    "/api/v1/directory//users",
                    "/api/v1/directory/./users",
                    "/api/v1/partner/..;/partner-access/sessions",
                    "/api/v1/partner/%2e%2e/partner-access/sessions")) {
                int statut = mvc.perform(as(get(java.net.URI.create(brute)), ACCOUNT, null, "consultant")
                                .header(DelegationHeaders.DELEGATION, "delegation"))
                        .andReturn().getResponse().getStatus();
                // 400 quand le pare-feu de Spring l'arrête le premier, 403 sinon.
                assertThat(statut).as(brute).isIn(400, 403);
            }
            verifyNoInteractions(directory);
            verify(service, never()).sessionsOf(any());
        }
    }

}
