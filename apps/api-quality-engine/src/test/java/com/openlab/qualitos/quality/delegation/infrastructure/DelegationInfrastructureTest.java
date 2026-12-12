package com.openlab.qualitos.quality.delegation.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.Introspection;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.RequestFacts;
import com.openlab.qualitos.quality.delegation.domain.DelegatedPrincipal;
import com.openlab.qualitos.quality.delegation.domain.DelegationScope;
import com.openlab.qualitos.quality.delegation.domain.DelegationUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** L'introspection auprès d'api-core et l'écriture dans la piste du client. */
class DelegationInfrastructureTest {

    private static final UUID ACCOUNT = UUID.fromString("00000000-0000-0000-0000-00000000b001");
    private static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-00000000a001");

    @Nested
    @DisplayName("l'introspection")
    class Introspecter {

        private MockRestServiceServer server;
        private CoreDelegationIntrospector introspector;

        @BeforeEach
        void setUp() {
            RestClient.Builder builder = RestClient.builder();
            server = MockRestServiceServer.bindTo(builder).build();
            introspector = new CoreDelegationIntrospector("http://core:8081/", builder.build());
        }

        @Test
        @DisplayName("propage les deux jetons et lit une session active")
        void active() {
            server.expect(requestTo("http://core:8081/api/v1/delegation/introspect?write=true"))
                    .andExpect(method(HttpMethod.GET))
                    .andExpect(header("Authorization", "Bearer kc"))
                    .andExpect(header("X-Qualitos-Delegation", "d"))
                    .andRespond(withSuccess("""
                            {"active":true,"reason":null,"tenantId":"%s","delegation":{
                             "sessionId":"%s","tenantId":"%s","accountId":"%s","consultantName":"Jeanne",
                             "firmId":"%s","firmName":"Alpha","kind":"PUBLISHER","engagementId":"%s",
                             "scope":"INTERVENE","expiresAt":"2026-12-11T17:00:00Z"}}
                            """.formatted(TENANT, SESSION, TENANT, ACCOUNT, UUID.randomUUID(), UUID.randomUUID()),
                            MediaType.APPLICATION_JSON));

            Introspection r = introspector.introspect("kc", "d", true);

            assertThat(r.active()).isTrue();
            assertThat(r.principal().tenantId()).isEqualTo(TENANT);
            assertThat(r.principal().accountId()).isEqualTo(ACCOUNT);
            assertThat(r.principal().scope()).isEqualTo(DelegationScope.INTERVENE);
            assertThat(r.principal().publisherSupport()).isTrue();
            server.verify();
        }

        @Test
        @DisplayName("lit un refus, avec sa raison et son client")
        void inactive() {
            server.expect(requestTo("http://core:8081/api/v1/delegation/introspect?write=false"))
                    .andRespond(withSuccess("{\"active\":false,\"reason\":\"repris\",\"tenantId\":\"" + TENANT
                            + "\",\"delegation\":null}", MediaType.APPLICATION_JSON));
            Introspection r = introspector.introspect("kc", "d", false);
            assertThat(r.active()).isFalse();
            assertThat(r.reason()).isEqualTo("repris");
            assertThat(r.tenantId()).isEqualTo(TENANT);
            assertThat(r.principal()).isNull();
        }

        @Test
        @DisplayName("une erreur d'api-core, une réponse vide ou incomplète : échec fermé")
        void echec_ferme() {
            server.expect(requestTo("http://core:8081/api/v1/delegation/introspect?write=false"))
                    .andRespond(withStatus(HttpStatus.BAD_GATEWAY));
            assertThatThrownBy(() -> introspector.introspect("kc", "d", false))
                    .isInstanceOf(DelegationUnavailableException.class);

            server.reset();
            server.expect(requestTo("http://core:8081/api/v1/delegation/introspect?write=false"))
                    .andRespond(withSuccess());
            assertThatThrownBy(() -> introspector.introspect("kc", "d", false))
                    .isInstanceOf(DelegationUnavailableException.class);

            server.reset();
            server.expect(requestTo("http://core:8081/api/v1/delegation/introspect?write=false"))
                    .andRespond(withSuccess("{\"active\":true,\"delegation\":{\"sessionId\":\"" + SESSION
                            + "\"}}", MediaType.APPLICATION_JSON));
            assertThatThrownBy(() -> introspector.introspect("kc", "d", false))
                    .isInstanceOf(DelegationUnavailableException.class)
                    .hasMessageContaining("incomplète");
        }

        @Test
        @DisplayName("sans adresse d'api-core, rien ne passe")
        void sans_adresse() {
            CoreDelegationIntrospector sans = new CoreDelegationIntrospector(" ", RestClient.create());
            assertThatThrownBy(() -> sans.introspect("kc", "d", false))
                    .isInstanceOf(DelegationUnavailableException.class);
            assertThatThrownBy(() -> new CoreDelegationIntrospector(null, RestClient.create())
                    .introspect("kc", "d", false)).isInstanceOf(DelegationUnavailableException.class);
        }
    }

    @Nested
    @DisplayName("la piste d'audit du client")
    class Piste {

        private AuditEventService events;
        private AuditLogDelegationAudit audit;

        @BeforeEach
        void setUp() {
            events = mock(AuditEventService.class);
            audit = new AuditLogDelegationAudit(events, new ObjectMapper());
        }

        private DelegatedPrincipal principal(DelegationScope scope) {
            return new DelegatedPrincipal(SESSION, TENANT, ACCOUNT, "Jeanne Martin", UUID.randomUUID(),
                    "Cabinet Alpha", "PARTNER", UUID.randomUUID(), scope, Instant.parse("2026-12-11T17:00:00Z"));
        }

        private AuditEventDto.RecordEventRequest ecrit() {
            ArgumentCaptor<AuditEventDto.RecordEventRequest> req =
                    ArgumentCaptor.forClass(AuditEventDto.RecordEventRequest.class);
            verify(events).recordForTenant(eq(TENANT), req.capture());
            return req.getValue();
        }

        @Test
        @DisplayName("une lecture servie : acteur externe réel, cabinet nommé, session en ressource")
        void lecture() {
            audit.served(principal(DelegationScope.READ),
                    new RequestFacts("GET", "/api/v1/nc", "10.0.0.1", "Mozilla"), 200);

            AuditEventDto.RecordEventRequest r = ecrit();
            assertThat(r.actorType()).isEqualTo(ActorType.EXTERNAL);
            assertThat(r.actorUserId()).isEqualTo(ACCOUNT);
            assertThat(r.action()).isEqualTo("delegation.read");
            assertThat(r.resourceType()).isEqualTo("delegated_session");
            assertThat(r.resourceId()).isEqualTo(SESSION);
            assertThat(r.summary()).isEqualTo("GET /api/v1/nc -> 200 : Jeanne Martin (Cabinet Alpha) pour le"
                    + " compte du client, session en lecture");
            assertThat(r.payloadJson()).contains("\"firmName\":\"Cabinet Alpha\"", "\"status\":200",
                    "\"scope\":\"READ\"");
            assertThat(r.ipAddress()).isEqualTo("10.0.0.1");
            assertThat(r.userAgent()).isEqualTo("Mozilla");
        }

        @Test
        @DisplayName("une écriture servie, même en échec, est une écriture")
        void ecriture() {
            audit.served(principal(DelegationScope.INTERVENE),
                    new RequestFacts("DELETE", "/api/v1/nc/1", null, null), 500);
            AuditEventDto.RecordEventRequest r = ecrit();
            assertThat(r.action()).isEqualTo("delegation.write");
            assertThat(r.summary()).contains("-> 500", "en intervention");
        }

        @Test
        @DisplayName("un refus est consigné, avec ou sans session connue, et un résumé trop long est coupé")
        void refus() {
            audit.refused(TENANT, ACCOUNT, null, new RequestFacts("GET", "/x".repeat(400), "1".repeat(80), null),
                    "repris");
            AuditEventDto.RecordEventRequest r = ecrit();
            assertThat(r.action()).isEqualTo("delegation.refused");
            assertThat(r.resourceId()).isNull();
            assertThat(r.summary()).hasSize(500).startsWith("GET /x/x");
            assertThat(r.ipAddress()).hasSize(64);
            assertThat(r.payloadJson()).contains("\"reason\":\"repris\"").doesNotContain("status");
        }

        @Test
        @DisplayName("un refus sur une session connue la nomme")
        void refus_session() {
            audit.refused(TENANT, ACCOUNT, principal(DelegationScope.READ),
                    new RequestFacts("POST", "/api/v1/nc", null, null), "lecture seule");
            AuditEventDto.RecordEventRequest r = ecrit();
            assertThat(r.resourceId()).isEqualTo(SESSION);
            assertThat(r.summary()).contains("Jeanne Martin (Cabinet Alpha)", "lecture seule");
        }
    }
}
