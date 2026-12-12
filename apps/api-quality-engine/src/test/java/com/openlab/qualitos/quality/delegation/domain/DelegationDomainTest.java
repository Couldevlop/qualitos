package com.openlab.qualitos.quality.delegation.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les règles d'une requête déléguée, sans Spring (ADR 0158 §5). */
class DelegationDomainTest {

    private static final UUID ACCOUNT = UUID.fromString("00000000-0000-0000-0000-00000000b001");

    private static DelegatedPrincipal principal(DelegationScope scope, String kind, String name, String firm) {
        return new DelegatedPrincipal(UUID.randomUUID(), UUID.randomUUID(), ACCOUNT, name,
                UUID.fromString("00000000-0000-0000-0000-00000000f001"), firm, kind, UUID.randomUUID(), scope,
                Instant.parse("2026-12-11T17:00:00Z"));
    }

    @Test
    @DisplayName("chaque portée donne un seul rôle métier, plus la marque de délégation — jamais un rôle d'administration")
    void autorites() {
        assertThat(principal(DelegationScope.READ, "PARTNER", "J", "C").authorities())
                .containsExactly("ROLE_AUDITOR", "ROLE_DELEGATED_SESSION");
        assertThat(principal(DelegationScope.INTERVENE, "PARTNER", "J", "C").authorities())
                .containsExactly("ROLE_QUALITY_MANAGER", "ROLE_DELEGATED_SESSION")
                .noneMatch(a -> a.contains("ADMIN"));
    }

    @Test
    @DisplayName("l'acteur se lit « personne (cabinet) », ou « (support de l'éditeur) »")
    void libelle() {
        assertThat(principal(DelegationScope.READ, "PARTNER", "Jeanne Martin", "Cabinet Alpha").actorLabel())
                .isEqualTo("Jeanne Martin (Cabinet Alpha)");
        DelegatedPrincipal editeur = principal(DelegationScope.READ, "PUBLISHER", "Paul", "QualitOS");
        assertThat(editeur.publisherSupport()).isTrue();
        assertThat(editeur.actorLabel()).isEqualTo("Paul (support de l'éditeur)");
        assertThat(principal(DelegationScope.READ, "PARTNER", " ", null).actorLabel())
                .isEqualTo(ACCOUNT + " (cabinet 00000000-0000-0000-0000-00000000f001)");
        assertThat(principal(DelegationScope.READ, "PARTNER", null, "").actorLabel())
                .startsWith(ACCOUNT.toString());
    }

    @Test
    @DisplayName("un principal sans session, client, compte ou portée n'existe pas")
    void complet() {
        assertThatThrownBy(() -> new DelegatedPrincipal(null, UUID.randomUUID(), ACCOUNT, null, null, null,
                null, null, DelegationScope.READ, null)).isInstanceOf(NullPointerException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "get", "HEAD", "OPTIONS"})
    @DisplayName("les lectures n'écrivent pas")
    void lectures(String methode) {
        assertThat(DelegatedRequestPolicy.isWrite(methode)).isFalse();
        assertThat(DelegatedRequestPolicy.refusal(DelegationScope.READ, methode, "/api/v1/nc")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    @DisplayName("sous un accord de lecture, rien qui écrive ; en intervention, oui")
    void ecritures(String methode) {
        assertThat(DelegatedRequestPolicy.isWrite(methode)).isTrue();
        assertThat(DelegatedRequestPolicy.refusal(DelegationScope.READ, methode, "/api/v1/nc"))
                .hasValueSatisfying(r -> assertThat(r).contains("lecture"));
        assertThat(DelegatedRequestPolicy.refusal(DelegationScope.INTERVENE, methode, "/api/v1/nc")).isEmpty();
    }

    @Test
    @DisplayName("une méthode absente compte comme une écriture : on ne devine pas une lecture")
    void methode_absente() {
        assertThat(DelegatedRequestPolicy.isWrite(null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/authz", "/api/v1/authz/roles", "/api/v1/api-keys", "/api/v1/webhooks/1",
            "/api/v1/tenant-modules", "/api/v1/platform/tenants/x/modules"})
    @DisplayName("les surfaces qui étendraient l'accès sont fermées, même en lecture et en intervention")
    void surfaces_fermees(String chemin) {
        assertThat(DelegatedRequestPolicy.refusal(DelegationScope.INTERVENE, "GET", chemin))
                .hasValueSatisfying(r -> assertThat(r).contains("pas ouverte"));
        assertThat(DelegatedRequestPolicy.refusal(DelegationScope.READ, "GET", chemin)).isPresent();
    }

    @Test
    @DisplayName("un préfixe voisin n'est pas une surface fermée")
    void prefixe_voisin() {
        assertThat(DelegatedRequestPolicy.refusal(DelegationScope.READ, "GET", "/api/v1/authzx")).isEmpty();
        assertThat(DelegatedRequestPolicy.refusal(DelegationScope.READ, "GET", null)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/%61uthz/roles", "/api/v1/api-keys%2F1", "/api/v1/authz;x/roles",
            "/api/v1//authz", "/api/v1/./authz", "/api/v1/x/../authz", "/api/v1/authz/.", "/api/v1/authz/..",
            "/api/v1\\authz"})
    @DisplayName("une adresse non canonique est refusée, même en intervention : on ne la normalise pas")
    void non_canonique(String brute) {
        assertThat(DelegatedRequestPolicy.isNonCanonical(brute)).isTrue();
        assertThat(DelegatedRequestPolicy.refusal(DelegationScope.INTERVENE, "GET", brute))
                .hasValueSatisfying(r -> assertThat(r).contains("non canonique"));
    }

    @Test
    @DisplayName("la casse et la barre finale ne font pas manquer une surface fermée")
    void casse_et_barre_finale() {
        assertThat(DelegatedRequestPolicy.refusal(DelegationScope.INTERVENE, "GET", "/API/v1/AuthZ/roles")).isPresent();
        assertThat(DelegatedRequestPolicy.refusal(DelegationScope.INTERVENE, "GET", "/api/v1/webhooks/")).isPresent();
        assertThat(DelegatedRequestPolicy.isNonCanonical("/api/v1/nc")).isFalse();
        assertThat(DelegatedRequestPolicy.isNonCanonical("")).isFalse();
    }

    @Test
    @DisplayName("les refus portent leur raison")
    void exceptions() {
        assertThat(new DelegationRefusedException("r")).hasMessage("r");
        RuntimeException cause = new RuntimeException();
        assertThat(new DelegationUnavailableException("u", cause)).hasCause(cause);
    }
}
