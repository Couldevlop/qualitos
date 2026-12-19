package com.openlab.qualitos.quality.aigateway;

import com.openlab.qualitos.quality.ai.guard.AiGuardProperties;
import com.openlab.qualitos.quality.ai.guard.TokenBucketAiGuard;
import com.openlab.qualitos.quality.airouting.InMemoryAiProviderKeyRepository;
import com.openlab.qualitos.quality.airouting.InMemoryTenantAiPolicyRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Suppression de la collection vectorielle d'un client désigné, contre un serveur HTTP local. */
class AiGatewayForgetRagCollectionTest {

    private static final UUID TENANT = UUID.randomUUID();
    private HttpServer server;
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> claims = new AtomicReference<>();

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private AiGatewayClient clientReturning(int status, String body) {
        server.createContext("/", exchange -> {
            method.set(exchange.getRequestMethod());
            path.set(exchange.getRequestURI().getPath());
            claims.set(exchange.getRequestHeaders().getFirst("X-Dev-Claims"));
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, b.length == 0 ? -1 : b.length);
            if (b.length > 0) {
                exchange.getResponseBody().write(b);
            }
            exchange.close();
        });
        return new AiGatewayClient("http://localhost:" + server.getAddress().getPort(), 2000, 5000, "dev-claims",
                new TokenBucketAiGuard(new AiGuardProperties()),
                new AiServiceTokenProvider("", "", "", "", 30, 1000, 1000),
                InMemoryTenantAiPolicyRepository.noPolicy(),
                InMemoryAiProviderKeyRepository.noKeys());
    }

    @Test
    void the_collection_of_the_designated_tenant_is_deleted_and_named() {
        AiGatewayClient client = clientReturning(200, "{\"collection\":\"tenant_abc\",\"deleted\":true}");

        assertThat(client.forgetRagCollection(TENANT)).isEqualTo("tenant_abc");
        assertThat(method.get()).isEqualTo("DELETE");
        assertThat(path.get()).isEqualTo("/v1/ai/rag/collection");
        assertThat(claims.get()).contains(TENANT.toString());
    }

    @Test
    void an_unconfirmed_deletion_fails() {
        assertThatThrownBy(() -> clientReturning(200, "{\"collection\":\"tenant_abc\",\"deleted\":false}")
                .forgetRagCollection(TENANT)).isInstanceOf(AiGatewayException.class);
    }

    @Test
    void a_response_without_collection_fails() {
        assertThatThrownBy(() -> clientReturning(200, "{\"deleted\":true}").forgetRagCollection(TENANT))
                .isInstanceOf(AiGatewayException.class);
    }

    @Test
    void an_http_error_fails() {
        assertThatThrownBy(() -> clientReturning(503, "{\"detail\":\"qdrant down\"}").forgetRagCollection(TENANT))
                .isInstanceOf(AiGatewayException.class).hasMessageContaining("rag/collection");
    }

    @Test
    void a_missing_tenant_fails_without_calling() {
        AiGatewayClient client = clientReturning(200, "{}");

        assertThatThrownBy(() -> client.forgetRagCollection(null)).isInstanceOf(AiGatewayException.class);
        assertThat(method.get()).isNull();
    }
}
