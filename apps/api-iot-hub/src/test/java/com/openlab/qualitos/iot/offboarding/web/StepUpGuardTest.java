package com.openlab.qualitos.iot.offboarding.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class StepUpGuardTest {

    private final StepUpProperties properties = new StepUpProperties();
    private final StepUpGuard guard = new StepUpGuard(properties);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void authenticate(Consumer<Map<String, Object>> claims) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("editeur")
                .issuedAt(Instant.EPOCH).expiresAt(Instant.EPOCH.plusSeconds(60))
                .claims(claims).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @Test
    void defaults_match_the_quality_engine() {
        assertThat(properties.isEnforced()).isTrue();
        assertThat(properties.getAcceptedAcr()).containsExactly("2", "3", "gold", "mfa");
        assertThat(properties.getAcceptedAmr()).containsExactly("otp", "mfa", "hwk", "swk", "face", "fpt", "iris");
    }

    @Test
    void an_accepted_acr_satisfies_the_guard() {
        authenticate(c -> c.put("acr", "gold"));
        assertThatCode(() -> guard.require("effacer")).doesNotThrowAnyException();
    }

    @Test
    void acr_is_compared_ignoring_case_and_spaces() {
        properties.setAcceptedAcr(List.of(" GOLD "));
        authenticate(c -> c.put("acr", "gold "));
        assertThat(guard.satisfied()).isTrue();
    }

    @Test
    void an_unknown_acr_without_amr_is_refused_with_the_action() {
        authenticate(c -> c.put("acr", "silver"));
        assertThatThrownBy(() -> guard.require("effacer les données d'un client"))
                .isInstanceOf(StepUpRequiredException.class)
                .hasMessageContaining("effacer les données d'un client")
                .extracting(e -> ((StepUpRequiredException) e).getAction())
                .isEqualTo("effacer les données d'un client");
    }

    @Test
    void amr_as_a_list_is_read() {
        authenticate(c -> c.put("amr", List.of("pwd", "otp")));
        assertThat(guard.satisfied()).isTrue();
    }

    @Test
    void amr_as_a_single_string_is_read() {
        authenticate(c -> c.put("amr", "hwk"));
        assertThat(guard.satisfied()).isTrue();
    }

    @Test
    void amr_without_an_accepted_method_is_refused_and_null_entries_are_ignored() {
        authenticate(c -> c.put("amr", Arrays.asList(null, "pwd")));
        assertThat(guard.satisfied()).isFalse();
    }

    @Test
    void a_token_without_acr_nor_amr_is_refused() {
        authenticate(c -> c.put("scope", "openid"));
        assertThat(guard.satisfied()).isFalse();
    }

    @Test
    void missing_or_null_accepted_lists_refuse_everything() {
        properties.setAcceptedAcr(null);
        properties.setAcceptedAmr(Arrays.asList(null, "otp"));
        authenticate(c -> {
            c.put("acr", "gold");
            c.put("amr", "pwd");
        });
        assertThat(guard.satisfied()).isFalse();
    }

    @Test
    void without_a_jwt_there_is_no_proof() {
        assertThat(guard.satisfied()).isFalse();
        SecurityContextHolder.getContext().setAuthentication(
                mock(Authentication.class));
        assertThat(guard.satisfied()).isFalse();
    }

    @Test
    void a_disabled_requirement_lets_everything_through() {
        properties.setEnforced(false);
        assertThatCode(() -> guard.require("effacer")).doesNotThrowAnyException();
    }
}
