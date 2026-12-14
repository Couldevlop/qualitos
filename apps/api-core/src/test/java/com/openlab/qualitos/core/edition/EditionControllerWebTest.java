package com.openlab.qualitos.core.edition;

import com.openlab.qualitos.core.common.GlobalExceptionHandler;
import com.openlab.qualitos.core.config.SecurityConfig;
import com.openlab.qualitos.core.contributor.application.ContributorSeats;
import com.openlab.qualitos.core.contributor.application.ContributorUsage;
import com.openlab.qualitos.core.user.UserRepository;
import com.openlab.qualitos.licensing.application.Licensing;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code GET /api/v1/edition} : les champs d'avant gardent leur nom, et les places
 * de contributeurs s'y ajoutent, membres et consultants séparés (ADR 0162).
 */
@WebMvcTest(EditionController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
@DisplayName("Édition — places de contributeurs exposées (ADR 0162)")
class EditionControllerWebTest {

    private static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    private static final Instant NOW = TestLicenses.ISSUED.plus(Duration.ofDays(30));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private Licensing licensing;
    @MockitoBean
    private UserRepository users;
    @MockitoBean
    private ContributorSeats seats;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    private String bearer(UUID tenant) {
        String valeur = "jeton-" + tenant;
        Map<String, Object> claims = new java.util.HashMap<>();
        claims.put("sub", UUID.randomUUID().toString());
        claims.put("realm_access", Map.of("roles", List.of("admin_tenant")));
        if (tenant != null) {
            claims.put("tenant_id", tenant.toString());
        }
        given(jwtDecoder.decode(valeur)).willReturn(new Jwt(valeur, NOW, NOW.plusSeconds(3600),
                Map.of("alg", "RS256"), claims));
        return "Bearer " + valeur;
    }

    private void licence(int maxUsers) {
        Licensing reelle = TestLicenses.onPrem(TestLicenses.license(TENANT, "PRO", Set.of("*"), maxUsers), NOW);
        given(licensing.state()).willReturn(reelle.state());
        given(licensing.isOnPrem()).willReturn(true);
    }

    @Test
    @DisplayName("on-premise : plafond, membres actifs et places de contributeurs, membres et consultants")
    void contributors() throws Exception {
        licence(25);
        given(users.countByTenantIdAndActiveTrue(TENANT)).willReturn(31L);
        given(seats.usage(TENANT)).willReturn(new ContributorUsage(18, 3, 13));

        mvc.perform(get("/api/v1/edition").header("Authorization", bearer(TENANT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.edition").value("ONPREM"))
                .andExpect(jsonPath("$.maxUsers").value(25))
                .andExpect(jsonPath("$.activeUsers").value(31))
                .andExpect(jsonPath("$.contributors").value(21))
                .andExpect(jsonPath("$.contributorMembers").value(18))
                .andExpect(jsonPath("$.contributorConsultants").value(3))
                .andExpect(jsonPath("$.readers").value(13));
    }

    @Test
    @DisplayName("sans client dans le jeton, les décomptes sont absents")
    void noTenant() throws Exception {
        licence(25);

        mvc.perform(get("/api/v1/edition").header("Authorization", bearer(null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxUsers").value(25))
                .andExpect(jsonPath("$.activeUsers").value(nullValue()))
                .andExpect(jsonPath("$.contributors").value(nullValue()))
                .andExpect(jsonPath("$.readers").value(nullValue()));
        verifyNoInteractions(seats);
    }

    @Test
    @DisplayName("SaaS : pas de licence, rien à compter")
    void saas() throws Exception {
        given(licensing.state()).willReturn(Licensing.saas(Clock.systemUTC()).state());

        mvc.perform(get("/api/v1/edition").header("Authorization", bearer(TENANT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.edition").value("SAAS"))
                .andExpect(jsonPath("$.maxUsers").value(nullValue()))
                .andExpect(jsonPath("$.contributors").value(nullValue()));
        verifyNoInteractions(seats);
    }

    @Test
    @DisplayName("sans jeton : 401")
    void anonymous() throws Exception {
        mvc.perform(get("/api/v1/edition")).andExpect(status().isUnauthorized());
    }
}
