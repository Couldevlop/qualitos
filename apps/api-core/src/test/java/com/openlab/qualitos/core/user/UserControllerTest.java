package com.openlab.qualitos.core.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.core.common.GlobalExceptionHandler;
import com.openlab.qualitos.core.common.MissingTenantContextException;
import com.openlab.qualitos.core.config.SecurityConfig;
import com.openlab.qualitos.core.identity.InvalidRoleException;
import com.openlab.qualitos.core.identity.IdentityProviderException;
import com.openlab.qualitos.core.identity.AccountAlreadyExistsException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UserController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
@DisplayName("UserController")
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private UserService userService;

    // JwtDecoder requis par SecurityConfig (oauth2ResourceServer + TenantJwtFilter)
    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID TENANT_ID = UUID.randomUUID();

    private UserDto.Response sampleResponse() {
        return new UserDto.Response(
                USER_ID, TENANT_ID, "kc-abc", "alice@acme.com",
                Set.of("QUALITY_MANAGER"), true, null, Instant.now(), Instant.now());
    }

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor adminJwt() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor superAdminJwt() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
    }

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor userJwt() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    /** Administrateur DU TENANT — §16 : il gère les utilisateurs de son organisation. */
    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor tenantAdminJwt() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN_TENANT"));
    }

    /**
     * Habilitation de l'équipe par le tenant lui-même (§16). L'API utilisateurs
     * n'était ouverte qu'à ADMIN et SUPER_ADMIN : un administrateur de tenant ne
     * pouvait donc ni voir sa propre équipe, ni lui donner un rôle — il fallait
     * passer par l'éditeur de la plateforme pour le moindre arrivant. Le service
     * lit déjà le tenant dans le JWT : la portée reste celle de l'organisation.
     */
    @Nested
    @DisplayName("Habilitations gérées par l'administrateur du tenant")
    class TenantAdminManagesItsTeam {

        @Test
        @DisplayName("liste l'équipe de son tenant")
        void listsItsOwnTeam() throws Exception {
            given(userService.findAll(any(Pageable.class)))
                    .willReturn(new PageImpl<>(List.of(sampleResponse())));

            mockMvc.perform(get("/api/v1/users").with(tenantAdminJwt()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].email").value("alice@acme.com"));
        }

        @Test
        @DisplayName("attribue un rôle à un membre de son équipe")
        void grantsARoleToATeamMember() throws Exception {
            given(userService.update(eq(USER_ID), any(UserDto.UpdateRequest.class)))
                    .willReturn(sampleResponse());

            mockMvc.perform(put("/api/v1/users/{id}", USER_ID)
                            .with(tenantAdminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    new UserDto.UpdateRequest(Set.of("QUALITY_MANAGER"), true, null))))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("un auditeur externe sans date de fin est refusé en 422 sur le champ de la date (ADR 0159)")
        void externalAuditorWithoutDeadlineIs422() throws Exception {
            given(userService.update(eq(USER_ID), any(UserDto.UpdateRequest.class))).willThrow(
                    new com.openlab.qualitos.core.externalaccess.domain.ExternalAccessDeadlineException("indiquez-la"));

            mockMvc.perform(put("/api/v1/users/{id}", USER_ID)
                            .with(tenantAdminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"roles\":[\"external_auditor\"],\"accessEndsOn\":null}"))
                    .andExpect(status().is(422))
                    .andExpect(jsonPath("$.field").value("accessEndsOn"));
        }

        @Test
        @DisplayName("un jeton d'auditeur externe sans échéance est refusé par la chaîne de sécurité (ADR 0159)")
        void externalAuditorTokenWithoutDeadlineIsRefusedByTheChain() throws Exception {
            mockMvc.perform(get("/api/v1/users").with(jwt()
                            .jwt(j -> j.claim("realm_access", java.util.Map.of("roles",
                                    java.util.List.of("external_auditor", "admin_tenant"))))
                            .authorities(new SimpleGrantedAuthority("ROLE_ADMIN_TENANT"))))
                    .andExpect(status().isForbidden())
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("external-access-ended")));
        }

        @Test
        @DisplayName("retire l'accès d'un membre")
        void deactivatesATeamMember() throws Exception {
            doNothing().when(userService).deactivate(USER_ID);

            mockMvc.perform(delete("/api/v1/users/{id}", USER_ID).with(tenantAdminJwt()))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("un simple utilisateur reste refusé")
        void plainUserStillRefused() throws Exception {
            // L'ouverture porte sur le rôle d'administration du tenant, pas sur tous.
            mockMvc.perform(put("/api/v1/users/{id}", USER_ID)
                            .with(userJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    new UserDto.UpdateRequest(Set.of("ADMIN"), true, null))))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("GET /api/v1/users")
    class ListUsers {

        @Test
        @DisplayName("Returns 200 for ADMIN")
        void returns200ForAdmin() throws Exception {
            given(userService.findAll(any(Pageable.class)))
                    .willReturn(new PageImpl<>(List.of(sampleResponse())));

            mockMvc.perform(get("/api/v1/users").with(adminJwt()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].email").value("alice@acme.com"));
        }

        @Test
        @DisplayName("Returns 200 for SUPER_ADMIN")
        void returns200ForSuperAdmin() throws Exception {
            given(userService.findAll(any(Pageable.class)))
                    .willReturn(new PageImpl<>(List.of(sampleResponse())));

            mockMvc.perform(get("/api/v1/users").with(superAdminJwt()))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Returns 403 for USER role")
        void returns403ForUserRole() throws Exception {
            mockMvc.perform(get("/api/v1/users").with(userJwt()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Returns 401 when unauthenticated")
        void returns401WhenUnauthenticated() throws Exception {
            mockMvc.perform(get("/api/v1/users"))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("GET /api/v1/users/{id}")
    class GetUser {

        @Test
        @DisplayName("Returns 200 with user for ADMIN")
        void returns200WithUser() throws Exception {
            given(userService.findById(USER_ID)).willReturn(sampleResponse());

            mockMvc.perform(get("/api/v1/users/{id}", USER_ID).with(adminJwt()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(USER_ID.toString()))
                    .andExpect(jsonPath("$.email").value("alice@acme.com"));
        }

        @Test
        @DisplayName("Returns 404 when user not found")
        void returns404WhenNotFound() throws Exception {
            given(userService.findById(USER_ID))
                    .willThrow(new UserNotFoundException(USER_ID));

            mockMvc.perform(get("/api/v1/users/{id}", USER_ID).with(adminJwt()))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("GET /api/v1/users/by-keycloak/{keycloakId}")
    class GetUserByKeycloakId {

        @Test
        @DisplayName("Returns 200 with user for ADMIN")
        void returns200WithUser() throws Exception {
            given(userService.findByKeycloakId("kc-abc")).willReturn(sampleResponse());

            mockMvc.perform(get("/api/v1/users/by-keycloak/kc-abc").with(adminJwt()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.keycloakId").value("kc-abc"));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/users")
    class CreateUser {

        @Test
        @DisplayName("Returns 201 with Location header when created")
        void returns201WithLocation() throws Exception {
            UserDto.CreateRequest request = new UserDto.CreateRequest(
                    "kc-new", "bob@acme.com", Set.of("USER"));

            given(userService.create(any())).willReturn(sampleResponse());

            mockMvc.perform(post("/api/v1/users")
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(header().exists("Location"));
        }

        @Test
        @DisplayName("Returns 400 when keycloakId is blank")
        void returns400WhenKeycloakIdBlank() throws Exception {
            String body = """
                    {"keycloakId": "", "email": "bob@acme.com", "roles": ["USER"]}
                    """;

            mockMvc.perform(post("/api/v1/users")
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Returns 400 when email is invalid")
        void returns400WhenEmailInvalid() throws Exception {
            String body = """
                    {"keycloakId": "kc-new", "email": "not-an-email", "roles": ["USER"]}
                    """;

            mockMvc.perform(post("/api/v1/users")
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Returns 409 when keycloakId already exists")
        void returns409WhenConflict() throws Exception {
            UserDto.CreateRequest request = new UserDto.CreateRequest(
                    "kc-existing", "other@acme.com", Set.of("USER"));
            given(userService.create(any()))
                    .willThrow(new UserAlreadyExistsException("kc-existing"));

            mockMvc.perform(post("/api/v1/users")
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Returns 401 when no tenant context in JWT")
        void returns401WhenMissingTenantContext() throws Exception {
            UserDto.CreateRequest request = new UserDto.CreateRequest(
                    "kc-new", "bob@acme.com", Set.of("USER"));
            given(userService.create(any()))
                    .willThrow(new MissingTenantContextException());

            mockMvc.perform(post("/api/v1/users")
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("PUT /api/v1/users/{id}")
    class UpdateUser {

        @Test
        @DisplayName("Returns 200 with updated user")
        void returns200WhenUpdated() throws Exception {
            UserDto.UpdateRequest request = new UserDto.UpdateRequest(
                    Set.of("AUDITOR"), true, null);
            UserDto.Response updated = new UserDto.Response(
                    USER_ID, TENANT_ID, "kc-abc", "alice@acme.com",
                    Set.of("AUDITOR"), true, null, Instant.now(), Instant.now());

            given(userService.update(eq(USER_ID), any())).willReturn(updated);

            mockMvc.perform(put("/api/v1/users/{id}", USER_ID)
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.roles[0]").value("AUDITOR"));
        }

        @Test
        @DisplayName("Returns 400 when roles are empty")
        void returns400WhenRolesEmpty() throws Exception {
            String body = """
                    {"roles": []}
                    """;

            mockMvc.perform(put("/api/v1/users/{id}", USER_ID)
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("DELETE /api/v1/users/{id}")
    class DeactivateUser {

        @Test
        @DisplayName("Returns 204 when deactivated")
        void returns204WhenDeactivated() throws Exception {
            doNothing().when(userService).deactivate(USER_ID);

            mockMvc.perform(delete("/api/v1/users/{id}", USER_ID).with(adminJwt()))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("Returns 404 when user not found")
        void returns404WhenNotFound() throws Exception {
            doThrow(new UserNotFoundException(USER_ID)).when(userService).deactivate(USER_ID);

            mockMvc.perform(delete("/api/v1/users/{id}", USER_ID).with(adminJwt()))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("POST /api/v1/users/invite")
    class InviteUser {

        static final String CORPS = "{\"email\":\"bob@acme.fr\",\"firstName\":\"Bob\",\"roles\":[\"quality_manager\"]}";

        @Test
        @DisplayName("L'administrateur du client invite ; le mot de passe provisoire ne se met pas en cache")
        void tenantAdminInvites() throws Exception {
            given(userService.invite(any())).willReturn(new UserDto.InviteResponse(sampleResponse(), "xxxx-xxxx-xxxx", false));

            mockMvc.perform(post("/api/v1/users/invite").with(tenantAdminJwt())
                            .contentType(MediaType.APPLICATION_JSON).content(CORPS))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(header().exists("Location"))
                    .andExpect(jsonPath("$.temporaryPassword").value("xxxx-xxxx-xxxx"));
        }

        @Test
        @DisplayName("Un simple utilisateur n'invite pas ; un corps invalide est refusé")
        void refus() throws Exception {
            mockMvc.perform(post("/api/v1/users/invite").with(userJwt())
                            .contentType(MediaType.APPLICATION_JSON).content(CORPS))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/v1/users/invite").with(tenantAdminJwt())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"pas-un-email\",\"roles\":[]}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Adresse déjà prise : 409 ; rôle non attribuable : 422 ; fournisseur indisponible : 502")
        void erreursDuFournisseur() throws Exception {
            given(userService.invite(any()))
                    .willThrow(new AccountAlreadyExistsException("bob@acme.fr"))
                    .willThrow(new InvalidRoleException("Rôle non attribuable : super_admin"))
                    .willThrow(new IdentityProviderException("Le fournisseur d'identité n'est pas configuré"));
            for (int attendu : new int[]{409, 422, 502}) {
                mockMvc.perform(post("/api/v1/users/invite").with(tenantAdminJwt())
                                .contentType(MediaType.APPLICATION_JSON).content(CORPS))
                        .andExpect(status().is(attendu));
            }
        }
    }
}
