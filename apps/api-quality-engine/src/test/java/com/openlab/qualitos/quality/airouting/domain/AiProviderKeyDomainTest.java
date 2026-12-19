package com.openlab.qualitos.quality.airouting.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Une clé d'API ne se montre jamais, et une clé de fournisseur sait à qui elle appartient (ADR 0169). */
class AiProviderKeyDomainTest {

    private static final String SECRET = "s".repeat(20) + "WXYZ";
    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ADMIN = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");

    // ---- AiApiKey ------------------------------------------------------------------

    @Test
    void la_cle_se_lit_pour_le_chiffrement_et_ne_montre_que_ses_quatre_derniers_caracteres() {
        AiApiKey key = AiApiKey.of("  " + SECRET + "\n");

        assertThat(key.reveal()).isEqualTo(SECRET);
        assertThat(key.lastFour()).isEqualTo("WXYZ");
        assertThat(key.toString()).doesNotContain(SECRET).contains("****WXYZ");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "trop-courte", "cle-de-test-longue\r\nX-Evil: 1",
            "cle de test longue", "cle-de-test-longueé"})
    void une_valeur_qui_n_est_pas_une_cle_est_refusee_sans_etre_citee(String raw) {
        assertThatThrownBy(() -> AiApiKey.of(raw))
                .isInstanceOf(InvalidAiApiKeyException.class)
                .satisfies(e -> {
                    if (!raw.isBlank()) {
                        assertThat(e.getMessage()).doesNotContain(raw.strip());
                    }
                });
    }

    @Test
    void les_bornes_de_longueur_sont_celles_de_l_ai_service() {
        assertThat(AiApiKey.of("a".repeat(AiApiKey.MIN_LENGTH)).lastFour()).isEqualTo("aaaa");
        assertThat(AiApiKey.of("b".repeat(AiApiKey.MAX_LENGTH)).lastFour()).isEqualTo("bbbb");
        assertThatThrownBy(() -> AiApiKey.of("a".repeat(AiApiKey.MIN_LENGTH - 1)))
                .isInstanceOf(InvalidAiApiKeyException.class);
        assertThatThrownBy(() -> AiApiKey.of("b".repeat(AiApiKey.MAX_LENGTH + 1)))
                .isInstanceOf(InvalidAiApiKeyException.class);
        assertThatThrownBy(() -> AiApiKey.of(null)).isInstanceOf(InvalidAiApiKeyException.class);
    }

    // ---- AiProviderKey ---------------------------------------------------------------

    @Test
    void une_cle_de_plateforme_n_a_pas_de_client_et_une_cle_de_client_le_designe() {
        AiProviderKey platform = AiProviderKey.platform(AiProvider.MISTRAL, "chiffre", "WXYZ", NOW, ADMIN);
        AiProviderKey own = AiProviderKey.forTenant(TENANT, AiProvider.ANTHROPIC, "chiffre", "WXYZ", NOW, ADMIN);

        assertThat(platform.getScope()).isEqualTo(AiKeyScope.PLATFORM);
        assertThat(platform.getTenantId()).isEmpty();
        assertThat(own.getScope()).isEqualTo(AiKeyScope.TENANT);
        assertThat(own.getTenantId()).contains(TENANT);
        assertThat(own.getProvider()).isEqualTo(AiProvider.ANTHROPIC);
        assertThat(own.getCipherText()).isEqualTo("chiffre");
        assertThat(own.getLastFour()).isEqualTo("WXYZ");
        assertThat(own.getUpdatedAt()).isEqualTo(NOW);
        assertThat(own.getUpdatedBy()).isEqualTo(ADMIN);
    }

    @Test
    void la_portee_et_le_client_doivent_concorder() {
        assertThatThrownBy(() -> new AiProviderKey(AiKeyScope.PLATFORM, TENANT, AiProvider.MISTRAL,
                "chiffre", "WXYZ", NOW, ADMIN)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AiProviderKey(AiKeyScope.TENANT, null, AiProvider.MISTRAL,
                "chiffre", "WXYZ", NOW, ADMIN)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AiProviderKey.forTenant(null, AiProvider.MISTRAL, "chiffre", "WXYZ", NOW, ADMIN))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void le_modele_local_n_a_pas_de_cle() {
        assertThatThrownBy(() -> AiProviderKey.platform(AiProvider.OLLAMA, "chiffre", "WXYZ", NOW, ADMIN))
                .isInstanceOf(KeylessAiProviderException.class)
                .hasMessageContaining("ollama");
    }

    @Test
    void un_chiffre_et_quatre_caracteres_sont_exiges() {
        assertThatThrownBy(() -> AiProviderKey.platform(AiProvider.MISTRAL, " ", "WXYZ", NOW, ADMIN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AiProviderKey.platform(AiProvider.MISTRAL, null, "WXYZ", NOW, ADMIN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AiProviderKey.platform(AiProvider.MISTRAL, "chiffre", "XYZ", NOW, ADMIN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AiProviderKey.platform(AiProvider.MISTRAL, "chiffre", null, NOW, ADMIN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AiProviderKey.platform(AiProvider.MISTRAL, "chiffre", "WXYZ", null, ADMIN))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> AiProviderKey.platform(AiProvider.MISTRAL, "chiffre", "WXYZ", NOW, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AiProviderKey(null, null, AiProvider.MISTRAL, "c", "WXYZ", NOW, ADMIN))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AiProviderKey(AiKeyScope.PLATFORM, null, null, "c", "WXYZ", NOW, ADMIN))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void la_trace_d_une_cle_ne_montre_ni_le_chiffre_ni_la_cle() {
        AiProviderKey own = AiProviderKey.forTenant(TENANT, AiProvider.MISTRAL, "CHIFFRE-SECRET", "WXYZ", NOW, ADMIN);
        AiProviderKey platform = AiProviderKey.platform(AiProvider.MISTRAL, "CHIFFRE-SECRET", "WXYZ", NOW, ADMIN);

        assertThat(own.toString()).doesNotContain("CHIFFRE-SECRET").contains("TENANT", "mistral", "****WXYZ");
        assertThat(platform.toString()).doesNotContain("CHIFFRE-SECRET").contains("PLATFORM", ",-,");
    }

    @Test
    void les_refus_se_lisent() {
        assertThat(new InvalidAiApiKeyException().getMessage()).contains("16", "512");
        assertThat(new KeylessAiProviderException(AiProvider.OLLAMA).getMessage()).contains("ollama");
    }
}
