package com.openlab.qualitos.quality.aigateway;

import com.openlab.qualitos.quality.ai.guard.AiGuardProperties;
import com.openlab.qualitos.quality.ai.guard.TokenBucketAiGuard;
import com.openlab.qualitos.quality.airouting.InMemoryAiProviderKeyRepository;
import com.openlab.qualitos.quality.airouting.InMemoryTenantAiPolicyRepository;
import com.openlab.qualitos.quality.airouting.application.AiProviderKeyResolver;
import com.openlab.qualitos.quality.airouting.application.TenantAiPolicyResolver;
import com.openlab.qualitos.quality.airouting.domain.AiProvider;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKey;
import com.openlab.qualitos.quality.airouting.domain.TenantAiPolicy;
import com.openlab.qualitos.quality.airouting.infrastructure.SecretCipherAiKeyCipher;
import com.openlab.qualitos.quality.common.TenantContext;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Ce qui part réellement sur le réseau (ADR 0169) : la clé effective du client, en
 * en-tête et sous le nom de son fournisseur, sur les seuls appels au modèle.
 * Jamais dans le corps, jamais sur un calcul pur, jamais pour le modèle local.
 */
class AiGatewayProviderKeyHeadersTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OTHER = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID ADMIN = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String MASTER = "m".repeat(40);
    private static final String OWN_MISTRAL = "p".repeat(20) + "AAAA";
    private static final String PLATFORM_MISTRAL = "m".repeat(20) + "BBBB";
    private static final String PLATFORM_ANTHROPIC = "a".repeat(20) + "CCCC";
    private static final String MISTRAL_HEADER = "X-Provider-Key-Mistral";
    private static final String ANTHROPIC_HEADER = "X-Provider-Key-Anthropic";

    private HttpServer server;
    private int port;
    private final List<Headers> headers = new CopyOnWriteArrayList<>();
    private final List<String> bodies = new CopyOnWriteArrayList<>();
    private final InMemoryTenantAiPolicyRepository policies = new InMemoryTenantAiPolicyRepository();
    private final InMemoryAiProviderKeyRepository keys = new InMemoryAiProviderKeyRepository();
    private final SecretCipherAiKeyCipher cipher = new SecretCipherAiKeyCipher(MASTER);

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            headers.add(exchange.getRequestHeaders());
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] b = "{\"text\":\"ok\",\"provider\":\"mistral\",\"questions\":[]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, b.length);
            exchange.getResponseBody().write(b);
            exchange.close();
        });
        server.start();
        port = server.getAddress().getPort();
        TenantContext.setTenantId(TENANT.toString());
        keys.save(AiProviderKey.platform(AiProvider.MISTRAL, cipher.encrypt(PLATFORM_MISTRAL), "BBBB", Instant.now(), ADMIN));
        keys.save(AiProviderKey.platform(AiProvider.ANTHROPIC, cipher.encrypt(PLATFORM_ANTHROPIC), "CCCC", Instant.now(), ADMIN));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
        TenantContext.clear();
    }

    private AiGatewayClient client() {
        return new AiGatewayClient("http://localhost:" + port, 2000, 5000, "dev-claims",
                new TokenBucketAiGuard(new AiGuardProperties()),
                new AiServiceTokenProvider("", "", "", "", 30, 1000, 1000),
                new TenantAiPolicyResolver(policies), new AiProviderKeyResolver(keys, cipher));
    }

    private void pin(AiProvider provider) {
        policies.save(new TenantAiPolicy(TENANT, provider, Instant.now(), ADMIN));
    }

    @Test
    void un_client_epingle_sur_mistral_n_envoie_que_sa_cle_mistral_sur_chaque_appel_au_modele() {
        pin(AiProvider.MISTRAL);
        keys.save(AiProviderKey.forTenant(TENANT, AiProvider.MISTRAL, cipher.encrypt(OWN_MISTRAL), "AAAA",
                Instant.now(), ADMIN));
        AiGatewayClient c = client();

        c.complete("s", "u", 10);
        c.askNlq("q", 10);
        c.mockAudit(Map.of("standard_code", "iso-9001"), 1);
        c.ragQuery("quelle procédure ?", 3);

        assertThat(headers).hasSize(4).allSatisfy(h -> {
            assertThat(h.getFirst(MISTRAL_HEADER)).isEqualTo(OWN_MISTRAL);
            assertThat(h.containsKey(ANTHROPIC_HEADER)).isFalse();
        });
        assertThat(bodies).allSatisfy(b -> assertThat(b).doesNotContain(OWN_MISTRAL).doesNotContain(PLATFORM_MISTRAL));
    }

    @Test
    void sans_politique_chaque_fournisseur_externe_recoit_la_cle_qui_serait_la_sienne() {
        client().complete("s", "u", 10);

        assertThat(headers.get(0).getFirst(MISTRAL_HEADER)).isEqualTo(PLATFORM_MISTRAL);
        assertThat(headers.get(0).getFirst(ANTHROPIC_HEADER)).isEqualTo(PLATFORM_ANTHROPIC);
    }

    @Test
    void la_cle_d_un_client_ne_sert_jamais_un_autre_client() {
        keys.save(AiProviderKey.forTenant(OTHER, AiProvider.MISTRAL, cipher.encrypt(OWN_MISTRAL), "AAAA",
                Instant.now(), ADMIN));

        client().complete("s", "u", 10);

        assertThat(headers.get(0).getFirst(MISTRAL_HEADER)).isEqualTo(PLATFORM_MISTRAL);
    }

    @Test
    void un_client_sur_le_modele_local_n_envoie_aucune_cle() {
        pin(AiProvider.OLLAMA);

        client().complete("s", "u", 10);

        assertThat(headers.get(0).containsKey(MISTRAL_HEADER)).isFalse();
        assertThat(headers.get(0).containsKey(ANTHROPIC_HEADER)).isFalse();
    }

    @Test
    void les_calculs_purs_ne_portent_aucune_cle() {
        client().detectSpc(List.of(1.0, 2.0, 3.0), null, null);

        assertThat(headers.get(0).containsKey(MISTRAL_HEADER)).isFalse();
        assertThat(headers.get(0).containsKey(ANTHROPIC_HEADER)).isFalse();
    }

    @Test
    void une_cle_enregistree_mais_illisible_n_envoie_rien_et_ne_cite_pas_le_chiffre() {
        pin(AiProvider.MISTRAL);
        keys.save(AiProviderKey.forTenant(TENANT, AiProvider.MISTRAL, "CHIFFRE-ALTERE", "AAAA", Instant.now(), ADMIN));
        AiGatewayClient c = client();

        assertThatThrownBy(() -> c.complete("s", "u", 10))
                .isInstanceOf(AiGatewayException.class)
                .hasMessageNotContaining("CHIFFRE-ALTERE");
        assertThat(headers).isEmpty();
    }

    @Test
    void le_nom_d_en_tete_suit_le_fournisseur_et_le_modele_local_n_en_a_pas() {
        assertThat(AiGatewayClient.keyHeader(AiProvider.MISTRAL)).isEqualTo(MISTRAL_HEADER);
        assertThat(AiGatewayClient.keyHeader(AiProvider.ANTHROPIC)).isEqualTo(ANTHROPIC_HEADER);
        assertThatThrownBy(() -> AiGatewayClient.keyHeader(AiProvider.OLLAMA))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
