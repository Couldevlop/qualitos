package com.openlab.qualitos.quality.airouting.application;

import com.openlab.qualitos.quality.airouting.InMemoryAiProviderKeyRepository;
import com.openlab.qualitos.quality.airouting.domain.AiKeyScope;
import com.openlab.qualitos.quality.airouting.domain.AiProvider;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKey;
import com.openlab.qualitos.quality.airouting.domain.InvalidAiApiKeyException;
import com.openlab.qualitos.quality.airouting.domain.InvalidAiProviderException;
import com.openlab.qualitos.quality.airouting.domain.KeylessAiProviderException;
import com.openlab.qualitos.quality.airouting.infrastructure.SecretCipherAiKeyCipher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * La saisie des clés (ADR 0169), avec le VRAI chiffrement : ce qui arrive au dépôt
 * n'est jamais la clé, aucune vue ne la rend, chaque client ne touche que la sienne,
 * et le journal ne la contient pas.
 */
class AiProviderKeyAdminServiceTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OTHER = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID OPERATOR = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID ADMIN = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");
    private static final String MASTER = "m".repeat(40);
    private static final String RENEWED = "n".repeat(20) + "ABCD";
    private static final String PLATFORM_MISTRAL = "m".repeat(20) + "PPPP";
    private static final String PLATFORM_ANTHROPIC = "a".repeat(20) + "AAAA";
    private static final String SECRET = "s".repeat(20) + "WXYZ";

    private final InMemoryAiProviderKeyRepository repository = new InMemoryAiProviderKeyRepository();
    private final List<String> journal = new ArrayList<>();
    private final SecretCipherAiKeyCipher cipher = new SecretCipherAiKeyCipher(MASTER);
    private UUID currentTenant;
    private AiProviderKeyAdminService service;

    @BeforeEach
    void setUp() {
        currentTenant = TENANT;
        service = serviceWith(cipher);
    }

    private AiProviderKeyAdminService serviceWith(AiKeyCipher keyCipher) {
        AiRoutingContext context = new AiRoutingContext() {
            @Override public UUID requireTenantId() { return currentTenant; }
            @Override public UUID requireActorId() { return ADMIN; }
        };
        AiProviderKeyAuditPublisher audit = new AiProviderKeyAuditPublisher() {
            @Override
            public void stored(UUID journalTenant, AiKeyScope scope, UUID tenantId, AiProvider provider,
                               String lastFour, boolean replaced, UUID actor) {
                journal.add((replaced ? "replaced " : "stored ") + journalTenant + " " + scope + " " + tenantId
                        + " " + provider.wireName() + " " + lastFour + " by " + actor);
            }

            @Override
            public void removed(UUID journalTenant, AiKeyScope scope, UUID tenantId, AiProvider provider,
                                String lastFour, UUID actor) {
                journal.add("removed " + journalTenant + " " + scope + " " + tenantId + " "
                        + provider.wireName() + " " + lastFour + " by " + actor);
            }
        };
        return new AiProviderKeyAdminService(repository, keyCipher, context, audit, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void sans_cle_chaque_fournisseur_externe_est_liste_non_configure() {
        AiProviderKeyDto.Listing l = service.listTenant();

        assertThat(l.scope()).isEqualTo("TENANT");
        assertThat(l.vaultAvailable()).isTrue();
        assertThat(l.keys()).containsExactly(
                new AiProviderKeyDto.KeyView("anthropic", false, null, null, null),
                new AiProviderKeyDto.KeyView("mistral", false, null, null, null));
    }

    @Test
    void la_cle_du_client_est_chiffree_au_repos_et_jamais_rendue() {
        AiProviderKeyDto.Listing l = service.setTenant(new AiProviderKeyDto.SetCommand("mistral", SECRET));

        AiProviderKey stored = repository.findForTenant(TENANT, AiProvider.MISTRAL).orElseThrow();
        assertThat(stored.getCipherText()).isNotEqualTo(SECRET).doesNotContain(SECRET);
        assertThat(cipher.decrypt(stored.getCipherText())).isEqualTo(SECRET);
        assertThat(l.keys()).contains(new AiProviderKeyDto.KeyView("mistral", true, "WXYZ", NOW, ADMIN));
        assertThat(l.toString()).doesNotContain(SECRET);
        assertThat(journal).containsExactly("stored " + TENANT + " TENANT " + TENANT + " mistral WXYZ by " + ADMIN);
        assertThat(String.join("|", journal)).doesNotContain(SECRET);
    }

    @Test
    void remplacer_une_cle_est_journalise_comme_un_remplacement() {
        service.setTenant(new AiProviderKeyDto.SetCommand("mistral", SECRET));
        service.setTenant(new AiProviderKeyDto.SetCommand("mistral", RENEWED));

        assertThat(repository.size()).isEqualTo(1);
        assertThat(journal).last().asString().startsWith("replaced ").contains("ABCD");
        assertThat(cipher.decrypt(repository.findForTenant(TENANT, AiProvider.MISTRAL).orElseThrow().getCipherText()))
                .isEqualTo(RENEWED);
    }

    @Test
    void un_client_ne_voit_ni_ne_retire_la_cle_d_un_autre() {
        service.setTenant(new AiProviderKeyDto.SetCommand("mistral", SECRET));

        currentTenant = OTHER;
        assertThat(service.listTenant().keys()).allMatch(k -> !k.configured());
        service.removeTenant("mistral");

        assertThat(repository.findForTenant(TENANT, AiProvider.MISTRAL)).isPresent();
        assertThat(journal).hasSize(1);
    }

    @Test
    void la_cle_de_plateforme_est_separee_des_cles_des_clients() {
        currentTenant = OPERATOR;
        AiProviderKeyDto.Listing l = service.setPlatform(new AiProviderKeyDto.SetCommand("anthropic", SECRET));

        assertThat(l.scope()).isEqualTo("PLATFORM");
        assertThat(l.keys()).contains(new AiProviderKeyDto.KeyView("anthropic", true, "WXYZ", NOW, ADMIN));
        assertThat(repository.findPlatform(AiProvider.ANTHROPIC)).isPresent();
        assertThat(repository.listForTenant(OPERATOR)).isEmpty();
        // L'acte de l'éditeur s'inscrit dans le journal de SON compte ; la clé n'a pas de client.
        assertThat(journal).containsExactly(
                "stored " + OPERATOR + " PLATFORM null anthropic WXYZ by " + ADMIN);

        currentTenant = TENANT;
        assertThat(service.listTenant().keys()).allMatch(k -> !k.configured());
    }

    @Test
    void retirer_la_cle_de_plateforme_puis_recommencer_ne_fait_rien_de_plus() {
        service.setPlatform(new AiProviderKeyDto.SetCommand("mistral", SECRET));
        service.setPlatform(new AiProviderKeyDto.SetCommand("mistral", SECRET));

        service.removePlatform("mistral");
        service.removePlatform("mistral");

        assertThat(repository.findPlatform(AiProvider.MISTRAL)).isEmpty();
        assertThat(journal).hasSize(3);
        assertThat(journal.get(1)).startsWith("replaced ");
        assertThat(journal.get(2)).startsWith("removed ").contains("PLATFORM", "mistral", "WXYZ");
        assertThat(service.listPlatform().keys()).allMatch(k -> !k.configured());
    }

    @Test
    void retirer_la_cle_du_client_le_rend_a_la_cle_de_plateforme() {
        service.setTenant(new AiProviderKeyDto.SetCommand("mistral", SECRET));

        AiProviderKeyDto.Listing l = service.removeTenant("mistral");

        assertThat(l.keys()).allMatch(k -> !k.configured());
        assertThat(journal).last().asString()
                .isEqualTo("removed " + TENANT + " TENANT " + TENANT + " mistral WXYZ by " + ADMIN);
        service.removeTenant("mistral");
        assertThat(journal).hasSize(2);
    }

    @Test
    void le_modele_local_et_un_fournisseur_inconnu_sont_refuses() {
        assertThatThrownBy(() -> service.setTenant(new AiProviderKeyDto.SetCommand("ollama", SECRET)))
                .isInstanceOf(KeylessAiProviderException.class);
        assertThatThrownBy(() -> service.setPlatform(new AiProviderKeyDto.SetCommand("ollama", SECRET)))
                .isInstanceOf(KeylessAiProviderException.class);
        assertThatThrownBy(() -> service.removeTenant("ollama")).isInstanceOf(KeylessAiProviderException.class);
        assertThatThrownBy(() -> service.removePlatform("openai")).isInstanceOf(InvalidAiProviderException.class);
        assertThat(repository.size()).isZero();
        assertThat(journal).isEmpty();
    }

    @Test
    void une_cle_mal_formee_n_ecrit_ni_ne_journalise_rien() {
        assertThatThrownBy(() -> service.setTenant(new AiProviderKeyDto.SetCommand("mistral", "courte")))
                .isInstanceOf(InvalidAiApiKeyException.class)
                .hasMessageNotContaining("courte");
        assertThatThrownBy(() -> service.setPlatform(new AiProviderKeyDto.SetCommand("mistral", null)))
                .isInstanceOf(InvalidAiApiKeyException.class);
        assertThat(repository.size()).isZero();
        assertThat(journal).isEmpty();
    }

    @Test
    void sans_cle_maitre_rien_ne_s_enregistre_en_clair() {
        AiProviderKeyAdminService closed = serviceWith(new SecretCipherAiKeyCipher(null));

        assertThat(closed.listTenant().vaultAvailable()).isFalse();
        assertThat(closed.listPlatform().vaultAvailable()).isFalse();
        assertThatThrownBy(() -> closed.setTenant(new AiProviderKeyDto.SetCommand("mistral", SECRET)))
                .isInstanceOf(AiKeyVaultUnavailableException.class);
        assertThatThrownBy(() -> closed.setPlatform(new AiProviderKeyDto.SetCommand("mistral", SECRET)))
                .isInstanceOf(AiKeyVaultUnavailableException.class);
        assertThat(repository.size()).isZero();
        assertThat(journal).isEmpty();
    }

    @Test
    void la_commande_ne_montre_pas_la_cle() {
        assertThat(new AiProviderKeyDto.SetCommand("mistral", SECRET).toString())
                .doesNotContain(SECRET).contains("mistral", "****");
    }

    @Test
    void le_resolveur_prefere_la_cle_du_client_a_celle_de_la_plateforme() {
        AiProviderKeyResolver resolver = new AiProviderKeyResolver(repository, cipher);
        service.setPlatform(new AiProviderKeyDto.SetCommand("mistral", PLATFORM_MISTRAL));
        service.setPlatform(new AiProviderKeyDto.SetCommand("anthropic", PLATFORM_ANTHROPIC));
        service.setTenant(new AiProviderKeyDto.SetCommand("mistral", SECRET));

        assertThat(resolver.keysFor(TENANT, Optional.empty())).containsOnly(
                java.util.Map.entry(AiProvider.MISTRAL, SECRET),
                java.util.Map.entry(AiProvider.ANTHROPIC, PLATFORM_ANTHROPIC));
        assertThat(resolver.keysFor(OTHER, Optional.empty())).containsOnly(
                java.util.Map.entry(AiProvider.MISTRAL, PLATFORM_MISTRAL),
                java.util.Map.entry(AiProvider.ANTHROPIC, PLATFORM_ANTHROPIC));
    }
}
