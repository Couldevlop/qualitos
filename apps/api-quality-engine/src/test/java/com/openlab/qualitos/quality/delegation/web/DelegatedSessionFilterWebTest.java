package com.openlab.qualitos.quality.delegation.web;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.config.SecurityConfig;
import com.openlab.qualitos.quality.delegation.application.DelegatedRequestService;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.RequestFacts;
import com.openlab.qualitos.quality.delegation.domain.DelegatedPrincipal;
import com.openlab.qualitos.quality.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.quality.delegation.domain.DelegationScope;
import com.openlab.qualitos.quality.delegation.domain.DelegationUnavailableException;
import com.openlab.qualitos.quality.industry.IndustryPackController;
import com.openlab.qualitos.quality.industry.IndustryPackService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La porte des requêtes déléguées dans la vraie chaîne de sécurité du moteur
 * (ADR 0158) : jeton Keycloak validé, puis jeton de délégation revérifié.
 */
@Tag("web")
@WebMvcTest(controllers = IndustryPackController.class)
@Import(SecurityConfig.class)
class DelegatedSessionFilterWebTest {

    private static final UUID ACCOUNT = UUID.fromString("00000000-0000-0000-0000-00000000b001");
    private static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-00000000c001");

    @Autowired MockMvc mvc;

    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean IndustryPackService packs;
    @MockitoBean DelegatedRequestService delegation;

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder req, String tenant, String... roles) {
        Jwt.Builder jwt = Jwt.withTokenValue("kc").header("alg", "RS256").subject(ACCOUNT.toString())
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300))
                .claim("realm_access", Map.of("roles", List.of(roles)));
        if (tenant != null) {
            jwt.claim("tenant_id", tenant);
        }
        when(jwtDecoder.decode("kc")).thenReturn(jwt.build());
        return req.header("Authorization", "Bearer kc");
    }

    private static DelegatedPrincipal principal(DelegationScope scope) {
        return new DelegatedPrincipal(UUID.randomUUID(), TENANT, ACCOUNT, "Jeanne", UUID.randomUUID(), "Alpha",
                "PARTNER", UUID.randomUUID(), scope, Instant.now().plusSeconds(3600));
    }

    @Test
    @DisplayName("une lecture admise s'exécute chez le client de la session, puis se consigne avec son statut")
    void lecture_admise() throws Exception {
        DelegatedPrincipal p = principal(DelegationScope.READ);
        when(delegation.admit(eq(ACCOUNT), eq("kc"), eq("d"), any())).thenReturn(p);
        AtomicReference<String> client = new AtomicReference<>();
        when(packs.myActiveActivations()).thenAnswer(inv -> {
            client.set(TenantContext.getTenantId());
            return List.of();
        });

        mvc.perform(as(get("/api/v1/industry-packs/my"), null, "consultant")
                        .header("X-Qualitos-Delegation", " d "))
                .andExpect(status().isOk());

        assertThat(client.get()).isEqualTo(TENANT.toString());
        ArgumentCaptor<RequestFacts> faits = ArgumentCaptor.forClass(RequestFacts.class);
        verify(delegation).served(eq(p), faits.capture(), eq(200));
        assertThat(faits.getValue().method()).isEqualTo("GET");
        assertThat(faits.getValue().path()).isEqualTo("/api/v1/industry-packs/my");
    }

    @Test
    @DisplayName("même en intervention, la session ne donne jamais un rôle d'administration — et le refus se consigne")
    void jamais_admin() throws Exception {
        DelegatedPrincipal p = principal(DelegationScope.INTERVENE);
        when(delegation.admit(eq(ACCOUNT), eq("kc"), eq("d"), any())).thenReturn(p);

        mvc.perform(as(post("/api/v1/industry-packs/ISO9001/activate"), null, "consultant", "admin_tenant")
                        .with(csrf()).contentType("application/json").content("{}")
                        .header("X-Qualitos-Delegation", "d"))
                .andExpect(status().isForbidden());

        verify(delegation).served(eq(p), any(), eq(403));
        verify(packs, never()).activate(any(), any());
    }

    @Test
    @DisplayName("api-core refuse : 403 avec la raison, rien n'est exécuté")
    void refus() throws Exception {
        when(delegation.admit(eq(ACCOUNT), eq("kc"), eq("d"), any()))
                .thenThrow(new DelegationRefusedException("Le client a repris cette session."));

        mvc.perform(as(get("/api/v1/industry-packs/my"), null, "consultant").header("X-Qualitos-Delegation", "d"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value("Le client a repris cette session."));
        verify(packs, never()).myActiveActivations();
        verify(delegation, never()).served(any(), any(), anyInt());
    }

    @Test
    @DisplayName("api-core injoignable : 503, échec fermé")
    void injoignable() throws Exception {
        when(delegation.admit(eq(ACCOUNT), eq("kc"), eq("d"), any()))
                .thenThrow(new DelegationUnavailableException("api-core muet"));

        mvc.perform(as(get("/api/v1/industry-packs/my"), null, "consultant").header("X-Qualitos-Delegation", "d"))
                .andExpect(status().isServiceUnavailable());
        verify(packs, never()).myActiveActivations();
    }

    @Test
    @DisplayName("un membre d'un client qui présente un jeton de délégation est refusé sans introspection")
    void membre() throws Exception {
        mvc.perform(as(get("/api/v1/industry-packs/my"), TENANT.toString(), "quality_manager")
                        .header("X-Qualitos-Delegation", "d"))
                .andExpect(status().isForbidden());
        verify(delegation, never()).admit(any(), any(), any(), any());
    }

    @Test
    @DisplayName("sans jeton Keycloak, le jeton de délégation seul ne vaut rien : 401")
    void sans_jeton() throws Exception {
        mvc.perform(get("/api/v1/industry-packs/my").header("X-Qualitos-Delegation", "d"))
                .andExpect(status().isUnauthorized());
        verify(delegation, never()).admit(any(), any(), any(), any());
    }

    @Test
    @DisplayName("une requête ordinaire ne passe pas par la délégation")
    void ordinaire() throws Exception {
        when(packs.myActiveActivations()).thenReturn(List.of());
        mvc.perform(as(get("/api/v1/industry-packs/my"), TENANT.toString(), "quality_manager"))
                .andExpect(status().isOk());
        verify(delegation, never()).admit(any(), any(), any(), any());
    }

    @Test
    @DisplayName("la chaîne d'autorisation ferme les surfaces sensibles, même si la politique du filtre les laissait passer")
    void barriere_spring() throws Exception {
        // Le service simulé admet tout : seule la règle de SecurityConfig peut refuser ici.
        DelegatedPrincipal p = principal(DelegationScope.INTERVENE);
        when(delegation.admit(eq(ACCOUNT), eq("kc"), eq("d"), any())).thenReturn(p);

        for (String chemin : List.of("/api/v1/authz/roles", "/api/v1/api-keys", "/api/v1/api-keys/",
                "/api/v1/webhooks/1", "/api/v1/tenant-modules", "/api/v1/platform/tenants")) {
            mvc.perform(as(get(chemin), null, "consultant", "admin_tenant").header("X-Qualitos-Delegation", "d"))
                    .andExpect(status().isForbidden());
        }
        verify(delegation, org.mockito.Mockito.times(6)).served(eq(p), any(), eq(403));
    }

    @Test
    @DisplayName("une adresse encodée ou relative vers une surface fermée n'atteint rien")
    void adresses_non_canoniques() throws Exception {
        DelegatedPrincipal p = principal(DelegationScope.INTERVENE);
        when(delegation.admit(eq(ACCOUNT), eq("kc"), eq("d"), any())).thenReturn(p);

        for (String brute : List.of("/api/v1/%61uthz/roles", "/api/v1/api-keys%2F1", "/api/v1/authz;x/roles",
                "/api/v1//authz", "/api/v1/./authz", "/api/v1/nc/../authz")) {
            int statut = mvc.perform(as(get(java.net.URI.create(brute)), null, "consultant", "admin_tenant")
                            .header("X-Qualitos-Delegation", "d"))
                    .andReturn().getResponse().getStatus();
            // 400 quand le pare-feu de Spring l'arrête le premier, 403 sinon.
            assertThat(statut).as(brute).isIn(400, 403);
        }
    }

    @Test
    @DisplayName("la barrière ne touche que les requêtes déléguées")
    void barriere_reservee_aux_delegues() {
        org.springframework.security.web.util.matcher.RequestMatcher fermees = DelegatedSessionFilter.closedSurfaces();
        org.springframework.mock.web.MockHttpServletRequest membre =
                new org.springframework.mock.web.MockHttpServletRequest("GET", "/api/v1/authz/roles");
        assertThat(fermees.matches(membre)).isFalse();
        membre.setAttribute(DelegatedSessionFilter.DELEGATED_ATTRIBUTE, Boolean.TRUE);
        assertThat(fermees.matches(membre)).isTrue();
        org.springframework.mock.web.MockHttpServletRequest nc =
                new org.springframework.mock.web.MockHttpServletRequest("GET", "/api/v1/nc");
        nc.setAttribute(DelegatedSessionFilter.DELEGATED_ATTRIBUTE, Boolean.TRUE);
        assertThat(fermees.matches(nc)).isFalse();
    }

    @Test
    @DisplayName("le détail d'un refus est échappé dans le JSON")
    void echappement() {
        assertThat(DelegatedSessionFilter.escape("a\"b\\c\nd\re\tf\u0001")).isEqualTo("a\\\"b\\\\c\\nd\\re\\tf\\u0001");
        assertThat(DelegatedSessionFilter.escape(null)).isEmpty();
    }
}
