package com.openlab.qualitos.quality.config;

import com.openlab.qualitos.quality.apikeys.application.ApiKeyService;
import com.openlab.qualitos.quality.apikeys.web.ApiKeyController;
import com.openlab.qualitos.quality.blockchain.application.AnchorVerificationService;
import com.openlab.qualitos.quality.blockchain.application.AnchoringService;
import com.openlab.qualitos.quality.blockchain.web.AnchoringController;
import com.openlab.qualitos.quality.capa.CapaController;
import com.openlab.qualitos.quality.capa.CapaService;
import com.openlab.qualitos.quality.nonconformity.NcController;
import com.openlab.qualitos.quality.nonconformity.NcService;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.industry.IndustryPackController;
import com.openlab.qualitos.quality.industry.IndustryPackService;
import com.openlab.qualitos.quality.tenantmodules.application.ModuleActivationService;
import com.openlab.qualitos.quality.tenantmodules.web.ModuleActivationController;
import com.openlab.qualitos.quality.workflow.WorkflowController;
import com.openlab.qualitos.quality.workflow.WorkflowService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * H1 (OWASP A01) — Vérifie les règles d'autorisation par URL de la
 * {@link SecurityConfig} sur les endpoints SENSIBLES : 403 pour un utilisateur non
 * admin, 2xx pour un admin. Les fonctions qualité courantes (NC, CAPA…) restent
 * accessibles aux authentifiés (non régressées : couvertes par leurs tests dédiés).
 *
 * <p>La {@code SecurityConfig} réelle est importée ; {@link JwtDecoder} est mocké
 * (les tests posent le principal via {@code @WithMockUser}, l'OAuth2 resource server
 * n'est donc jamais sollicité).</p>
 */
@Tag("web")
@WebMvcTest(controllers = {
        IndustryPackController.class, ApiKeyController.class, AnchoringController.class,
        ModuleActivationController.class, CapaController.class, WorkflowController.class,
        NcController.class})
@Import(SecurityConfig.class)
class SecurityConfigAuthorizationTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean IndustryPackService industryPackService;
    @MockitoBean ApiKeyService apiKeyService;
    @MockitoBean AnchoringService anchoringService;
    @MockitoBean AnchorVerificationService anchorVerificationService;
    @MockitoBean ModuleActivationService moduleActivationService;
    @MockitoBean CapaService capaService;
    @MockitoBean NcService ncService;
    @MockitoBean WorkflowService workflowService;

    @BeforeEach
    void ctx() { TenantContext.setTenantId(UUID.randomUUID().toString()); }

    @AfterEach
    void clr() { TenantContext.clear(); }

    // --- Industry pack activate : admin only ---

    @Test @WithMockUser(roles = "USER")
    void packActivate_nonAdmin_403() throws Exception {
        mockMvc.perform(post("/api/v1/industry-packs/manufacturing/activate").with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void packActivate_qualityManager_403() throws Exception {
        // QUALITY_MANAGER n'est pas admin : l'activation de pack lui est refusée.
        mockMvc.perform(post("/api/v1/industry-packs/manufacturing/activate").with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(roles = "ADMIN")
    void packActivate_admin_notForbidden() throws Exception {
        // Admin : autorisé (l'appel atteint le contrôleur ; le service mocké renvoie null,
        // mais on vérifie seulement l'absence de 403).
        mockMvc.perform(post("/api/v1/industry-packs/manufacturing/activate").with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().is(org.springframework.http.HttpStatus.OK.value()));
    }

    @Test @WithMockUser(roles = "ADMIN_TENANT")
    void packActivate_adminTenant_notForbidden() throws Exception {
        // Rôle réel du realm Keycloak (admin_tenant → ROLE_ADMIN_TENANT) : ne doit PAS
        // être verrouillé (régression de lock-out — cf. ADR 0020).
        mockMvc.perform(post("/api/v1/industry-packs/manufacturing/activate").with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().is(org.springframework.http.HttpStatus.OK.value()));
    }

    @Test @WithMockUser(roles = "USER")
    void packDeactivate_nonAdmin_403() throws Exception {
        mockMvc.perform(delete("/api/v1/industry-packs/manufacturing/activate").with(csrf()))
                .andExpect(status().isForbidden());
    }

    // --- API keys : admin only ---

    @Test @WithMockUser(roles = "USER")
    void apiKeys_nonAdmin_403() throws Exception {
        mockMvc.perform(post("/api/v1/api-keys").with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    // --- Blockchain anchor run : admin OR quality manager ---

    @Test @WithMockUser(roles = "USER")
    void anchorRun_plainUser_403() throws Exception {
        mockMvc.perform(post("/api/v1/blockchain/anchor/run").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void anchorRun_qualityManager_allowed() throws Exception {
        // Action d'intégrité légitime côté pilotage qualité : autorisée (pas de 403).
        mockMvc.perform(post("/api/v1/blockchain/anchor/run").with(csrf()))
                .andExpect(status().is(org.springframework.http.HttpStatus.OK.value()));
    }

    // --- Tenant-modules (administration tenant) : admin only ---

    @Test @WithMockUser(roles = "USER")
    void tenantModuleActivate_plainUser_403() throws Exception {
        mockMvc.perform(post("/api/v1/tenant-modules/activations").with(csrf())
                        .contentType("application/json")
                        .content("{\"moduleCode\":\"kpi\",\"expiresAt\":\"2026-12-31T00:00:00Z\"}"))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void tenantModuleActivate_qualityManager_403() throws Exception {
        // L'activation d'un module est une action d'administration tenant : refusée au
        // manager qualité (CLAUDE.md §16).
        mockMvc.perform(post("/api/v1/tenant-modules/activations").with(csrf())
                        .contentType("application/json")
                        .content("{\"moduleCode\":\"kpi\",\"expiresAt\":\"2026-12-31T00:00:00Z\"}"))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(roles = "ADMIN_TENANT")
    void tenantModuleActivate_adminTenant_403() throws Exception {
        // Le périmètre facturé d'un tenant se décide chez l'éditeur, pas chez le
        // client : l'administrateur du tenant CONSULTE ses modules, il ne s'en
        // attribue pas. Le laisser activer revenait à lui laisser ouvrir seul des
        // modules facturés à l'unité.
        mockMvc.perform(post("/api/v1/tenant-modules/activations").with(csrf())
                        .contentType("application/json")
                        .content("{\"moduleCode\":\"kpi\",\"expiresAt\":\"2026-12-31T00:00:00Z\"}"))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(roles = "SUPER_ADMIN")
    void tenantModuleActivate_superAdmin_allowed() throws Exception {
        mockMvc.perform(post("/api/v1/tenant-modules/activations").with(csrf())
                        .contentType("application/json")
                        .content("{\"moduleCode\":\"kpi\",\"expiresAt\":\"2026-12-31T00:00:00Z\"}"))
                .andExpect(status().is(org.springframework.http.HttpStatus.CREATED.value()));
    }

    @Test @WithMockUser(roles = "ADMIN_TENANT")
    void tenantModuleCatalog_adminTenant_allowed() throws Exception {
        // Voir reste indispensable : c'est ainsi que le tenant sait de quoi il
        // dispose, et ce qu'il peut demander à l'éditeur.
        mockMvc.perform(get("/api/v1/tenant-modules/catalog"))
                .andExpect(status().isOk());
    }

    // --- Suppression d'une ressource qualité (DELETE) : manager qualité ou plus ---

    @Test @WithMockUser(roles = "USER")
    void capaDelete_plainUser_403() throws Exception {
        // Un simple "user" ne peut pas supprimer une ressource qualité.
        mockMvc.perform(delete("/api/v1/capa/cases/{id}", UUID.randomUUID()).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void capaDelete_qualityManager_allowed() throws Exception {
        // Le manager qualité supprime dans son périmètre (pas de 403 ; 204 No Content).
        mockMvc.perform(delete("/api/v1/capa/cases/{id}", UUID.randomUUID()).with(csrf()))
                .andExpect(status().isNoContent());
    }

    @Test @WithMockUser(roles = "USER")
    void capaCreate_plainUser_403() throws Exception {
        // ADR 0078 : ouvrir un dossier CAPA est un geste de pilotage (capa.create),
        // refusé au user terrain par les droits livrés — AVANT la lecture du corps.
        mockMvc.perform(post("/api/v1/capa/cases").with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(roles = "USER")
    void ncCreate_plainUser_allowed() throws Exception {
        // Le user terrain DÉCLARE l'écart (nc.create) : pas de 403. Le corps
        // invalide → 400, ce qui prouve qu'on a passé la couche d'autorisation.
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }

    // --- Designer de workflow BPMN (§5.4) : édition réservée aux rôles qualité ---

    @Test @WithMockUser(roles = "USER")
    void workflowCreate_plainUser_403() throws Exception {
        // L'édition de processus n'est PAS une écriture terrain : refusée au user simple.
        mockMvc.perform(post("/api/v1/workflow/definitions").with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void workflowCreate_qualityManager_allowed() throws Exception {
        // Manager qualité : autorisé (pas de 403 ; corps invalide → 400 prouve le passage auth).
        mockMvc.perform(post("/api/v1/workflow/definitions").with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "ADMIN_TENANT")
    void workflowCreate_adminTenant_allowed() throws Exception {
        mockMvc.perform(post("/api/v1/workflow/definitions").with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "USER")
    void workflowUpdate_plainUser_403() throws Exception {
        mockMvc.perform(put("/api/v1/workflow/definitions/{id}", UUID.randomUUID()).with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test @WithMockUser(roles = "USER")
    void workflowDelete_plainUser_403() throws Exception {
        // Couvert par la règle DELETE générique /api/v1/** (manager qualité ou plus).
        mockMvc.perform(delete("/api/v1/workflow/definitions/{id}", UUID.randomUUID()).with(csrf()))
                .andExpect(status().isForbidden());
    }

    // --- Auditeur externe : l'accès se ferme à son échéance (ADR 0159) ---

    @Test
    void auditeurExterneSansEcheance_403_parLeFiltreDeLaChaine() throws Exception {
        mockMvc.perform(get("/api/v1/workflow/definitions").with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt()
                                .jwt(j -> j.claim("realm_access",
                                        java.util.Map.of("roles", java.util.List.of("external_auditor"))))
                                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                        "ROLE_EXTERNAL_AUDITOR"))))
                .andExpect(status().isForbidden())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("external-access-ended")));
    }

    @Test
    void auditeurExterneDansSaPeriode_passe() throws Exception {
        mockMvc.perform(get("/api/v1/workflow/definitions").with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt()
                                .jwt(j -> j.claim("realm_access",
                                                java.util.Map.of("roles", java.util.List.of("external_auditor")))
                                        .claim("access_until", "2999-01-01T00:00:00Z"))
                                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                        "ROLE_EXTERNAL_AUDITOR"))))
                .andExpect(status().is(not(org.springframework.http.HttpStatus.FORBIDDEN.value())));
    }

    @Test @WithMockUser
    void workflowList_authenticated_allowed() throws Exception {
        // Lecture : ouverte à tout authentifié (pas de 403). Le service mocké renvoie null
        // (page) ; on vérifie seulement l'absence de 403 d'autorisation.
        mockMvc.perform(get("/api/v1/workflow/definitions"))
                .andExpect(status().is(not(org.springframework.http.HttpStatus.FORBIDDEN.value())));
    }
}
