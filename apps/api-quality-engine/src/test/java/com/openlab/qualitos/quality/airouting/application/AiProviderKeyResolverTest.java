package com.openlab.qualitos.quality.airouting.application;

import com.openlab.qualitos.quality.airouting.InMemoryAiProviderKeyRepository;
import com.openlab.qualitos.quality.airouting.domain.AiProvider;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKey;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * La clé effective d'un client (ADR 0169) : la sienne, sinon celle de la
 * plateforme, sinon aucune. Le résolveur ne choisit jamais de fournisseur.
 */
class AiProviderKeyResolverTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OTHER = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID ADMIN = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");

    private final InMemoryAiProviderKeyRepository repository = new InMemoryAiProviderKeyRepository();

    /** Un « chiffrement » lisible pour ce test : seul le choix de la clé y est en jeu. */
    private final AiKeyCipher clearCipher = new AiKeyCipher() {
        @Override public boolean available() { return true; }
        @Override public String encrypt(String clear) { return "enc:" + clear; }
        @Override public String decrypt(String cipherText) {
            if (!cipherText.startsWith("enc:")) {
                throw new IllegalStateException("Decryption failure");
            }
            return cipherText.substring(4);
        }
    };

    private final AiProviderKeyResolver resolver = new AiProviderKeyResolver(repository, clearCipher);

    private void platform(AiProvider p, String key) {
        repository.save(AiProviderKey.platform(p, "enc:" + key, key.substring(key.length() - 4), NOW, ADMIN));
    }

    private void own(UUID tenant, AiProvider p, String key) {
        repository.save(AiProviderKey.forTenant(tenant, p, "enc:" + key, key.substring(key.length() - 4), NOW, ADMIN));
    }

    @Test
    void sans_rien_en_base_aucune_cle_n_est_jointe() {
        assertThat(resolver.keysFor(TENANT, Optional.empty())).isEmpty();
        assertThat(resolver.keysFor(TENANT, Optional.of(AiProvider.MISTRAL))).isEmpty();
        assertThat(resolver.hasKey(TENANT, AiProvider.MISTRAL)).isFalse();
    }

    @Test
    void un_client_epingle_ne_recoit_que_la_cle_de_son_fournisseur() {
        platform(AiProvider.MISTRAL, "plateforme-mistral");
        platform(AiProvider.ANTHROPIC, "plateforme-anthropic");

        assertThat(resolver.keysFor(TENANT, Optional.of(AiProvider.ANTHROPIC)))
                .containsExactly(Map.entry(AiProvider.ANTHROPIC, "plateforme-anthropic"));
    }

    @Test
    void un_client_epingle_sur_le_modele_local_ne_recoit_aucune_cle() {
        platform(AiProvider.MISTRAL, "plateforme-mistral");
        own(TENANT, AiProvider.MISTRAL, "propre-mistral");

        assertThat(resolver.keysFor(TENANT, Optional.of(AiProvider.OLLAMA))).isEmpty();
        assertThat(resolver.hasKey(TENANT, AiProvider.OLLAMA)).isFalse();
    }

    @Test
    void la_cle_du_client_prime_et_reste_la_sienne() {
        platform(AiProvider.MISTRAL, "plateforme-mistral");
        own(TENANT, AiProvider.MISTRAL, "propre-mistral");

        assertThat(resolver.keysFor(TENANT, Optional.empty()))
                .containsExactly(Map.entry(AiProvider.MISTRAL, "propre-mistral"));
        assertThat(resolver.keysFor(OTHER, Optional.empty()))
                .containsExactly(Map.entry(AiProvider.MISTRAL, "plateforme-mistral"));
        assertThat(resolver.hasKey(OTHER, AiProvider.MISTRAL)).isTrue();
        assertThat(resolver.hasKey(OTHER, AiProvider.ANTHROPIC)).isFalse();
    }

    @Test
    void une_cle_illisible_fait_echouer_au_lieu_de_se_replier() {
        platform(AiProvider.MISTRAL, "plateforme-mistral");
        repository.save(AiProviderKey.forTenant(TENANT, AiProvider.MISTRAL, "altere", "abcd", NOW, ADMIN));

        assertThatThrownBy(() -> resolver.keysFor(TENANT, Optional.of(AiProvider.MISTRAL)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void le_client_est_obligatoire() {
        assertThatThrownBy(() -> resolver.keysFor(null, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AiProviderKeyResolver(null, clearCipher)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AiProviderKeyResolver(repository, null)).isInstanceOf(NullPointerException.class);
    }
}
