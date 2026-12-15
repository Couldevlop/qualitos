package com.openlab.qualitos.core.offboarding.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.openlab.qualitos.core.identity.IdentityProvider;
import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;
import com.openlab.qualitos.core.offboarding.application.RemoteServiceException;
import com.openlab.qualitos.core.offboarding.application.SecondFactorRequiredException;
import com.openlab.qualitos.core.offboarding.domain.ArchiveFacts;
import com.openlab.qualitos.core.offboarding.domain.ErasureCertificate;
import com.openlab.qualitos.core.offboarding.domain.Offboarding;
import com.openlab.qualitos.core.offboarding.domain.StepReport;
import com.openlab.qualitos.core.platformaudit.PlatformAuditAction;
import com.openlab.qualitos.core.platformaudit.PlatformAuditService;
import com.openlab.qualitos.core.tenant.Tenant;
import com.openlab.qualitos.core.tenant.TenantRepository;
import com.openlab.qualitos.core.tenant.TenantService;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OffboardingAdaptersTest {

    private static final UUID TENANT = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");
    private static final String BASE = "http://engine";
    private static final String TOKEN = "jeton-editeur";

    private MockRestServiceServer server;
    private RestClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = builder.build();
        authenticate(Map.of("acr", "gold"));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void authenticate(Map<String, Object> claims) {
        Jwt.Builder b = Jwt.withTokenValue(TOKEN).header("alg", "none").subject("kc-1");
        claims.forEach(b::claim);
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(b.build(), List.of()));
    }

    private static String url(String path) {
        return BASE + "/api/v1/platform/offboarding/" + TENANT + path;
    }

    // ------------------------------------------------------------ moteur qualité

    @Test
    void the_engine_adapter_parses_export_and_purge_jobs_and_forwards_the_token() {
        QualityEngineOffboardingAdapter engine = new QualityEngineOffboardingAdapter(BASE, client);
        server.expect(requestTo(url("/export"))).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + TOKEN))
                .andExpect(content().contentType("application/zip"))
                .andRespond(withSuccess("{\"status\":\"RUNNING\",\"finishedAt\":null,\"failureReason\":null}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(url("/export"))).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"status\":\"DONE\",\"finishedAt\":\"2026-12-01T10:00:00Z\","
                        + "\"export\":{\"archiveSha256\":\"aa\",\"sizeBytes\":12,\"fileCount\":3,"
                        + "\"manifestSha256\":\"bb\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(url("/purge"))).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"status\":\"DONE\",\"finishedAt\":\"2026-12-01T10:00:00Z\","
                        + "\"purge\":{\"deletedRows\":{\"capa\":4},\"auditTrail\":{\"events\":5,\"counters\":1,"
                        + "\"anchorReceipts\":2},\"filesDeleted\":6,\"archivesDeleted\":1,"
                        + "\"ragCollection\":\"col\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(url("/purge"))).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"status\":\"FAILED\",\"failureReason\":\"x\",\"purge\":{}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(url("/export/link")))
                .andRespond(withSuccess("{\"url\":\"https://dl\",\"expiresAt\":\"2026-12-01T10:15:00Z\"}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(url("/certificate-seal"))).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"sha256\":\"cc\"}"))
                .andRespond(withSuccess("{\"signatureEnvelope\":\"env\",\"anchorRef\":\"ref\"}",
                        MediaType.APPLICATION_JSON));

        OffboardingPorts.ExportJob started = engine.startExport(TENANT, out -> out.write(1));
        assertThat(started.status()).isEqualTo(OffboardingPorts.JobStatus.RUNNING);
        assertThat(started.archive()).isNull();
        OffboardingPorts.ExportJob done = engine.exportJob(TENANT).orElseThrow();
        assertThat(done.archive()).isEqualTo(new ArchiveFacts("aa", 12, 3, "bb"));
        assertThat(done.finishedAt()).isEqualTo(T0);
        OffboardingPorts.PurgeJob purge = engine.startPurge(TENANT);
        assertThat(purge.counts()).containsEntry("capa", 4L).containsEntry("audit_events (piste d'audit)", 5L)
                .containsEntry("anchor_receipts (piste d'audit)", 2L).containsEntry("fichiers du stockage objet", 6L)
                .containsEntry("archives d'export", 1L);
        assertThat(purge.ragCollection()).isEqualTo("col");
        OffboardingPorts.PurgeJob failed = engine.purgeJob(TENANT).orElseThrow();
        assertThat(failed.status()).isEqualTo(OffboardingPorts.JobStatus.FAILED);
        assertThat(failed.failureReason()).isEqualTo("x");
        assertThat(failed.ragCollection()).isNull();
        assertThat(engine.exportLink(TENANT).url()).isEqualTo("https://dl");
        OffboardingPorts.Seal seal = engine.seal(TENANT, "cc");
        assertThat(seal.signatureEnvelope()).isEqualTo("env");
        assertThat(seal.anchorRef()).isEqualTo("ref");
        server.verify();
    }

    @Test
    void the_engine_adapter_maps_404_step_up_and_other_refusals() {
        QualityEngineOffboardingAdapter engine = new QualityEngineOffboardingAdapter(BASE, client);
        server.expect(requestTo(url("/export"))).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(url("/purge"))).andRespond(withStatus(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body("{\"type\":\"https://qualitos.io/errors/step-up-required\"}"));
        server.expect(requestTo(url("/purge"))).andRespond(withStatus(HttpStatus.CONFLICT));
        server.expect(requestTo(url("/purge"))).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        server.expect(requestTo(url("/certificate-seal"))).andRespond(withStatus(HttpStatus.FORBIDDEN).body("{}"));

        assertThat(engine.exportJob(TENANT)).isEmpty();
        assertThatThrownBy(() -> engine.startPurge(TENANT)).isInstanceOf(SecondFactorRequiredException.class);
        assertThatThrownBy(() -> engine.startPurge(TENANT)).isInstanceOf(RemoteServiceException.class);
        assertThatThrownBy(() -> engine.purgeJob(TENANT)).isInstanceOf(RemoteServiceException.class);
        assertThatThrownBy(() -> engine.seal(TENANT, "cc")).isInstanceOf(RemoteServiceException.class);
    }

    @Test
    void the_engine_adapter_refuses_an_empty_answer_a_missing_url_or_a_missing_token() {
        QualityEngineOffboardingAdapter engine = new QualityEngineOffboardingAdapter(BASE, client);
        server.expect(requestTo(url("/purge"))).andRespond(withSuccess());
        assertThatThrownBy(() -> engine.startPurge(TENANT)).isInstanceOf(RemoteServiceException.class);
        assertThatThrownBy(() -> new QualityEngineOffboardingAdapter(" ", client).startPurge(TENANT))
                .isInstanceOf(RemoteServiceException.class).hasMessageContaining("base-url");
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p"));
        assertThatThrownBy(() -> engine.startPurge(TENANT)).isInstanceOf(RemoteServiceException.class)
                .hasMessageContaining("jeton");
    }

    // ------------------------------------------------------------ hub IoT

    @Test
    void the_iot_client_reads_the_purge_counts_and_streams_the_export() throws IOException {
        IotHubClient iot = new IotHubClient("http://iot", client);
        String base = "http://iot/api/v1/platform/offboarding/" + TENANT;
        server.expect(requestTo(base + "/purge")).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + TOKEN))
                .andRespond(withSuccess("{\"deletedRows\":{\"iot_devices\":2,\"iot_telemetry\":9},"
                        + "\"aggregateRefreshed\":true}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(base + "/purge")).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(base + "/purge")).andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        server.expect(requestTo(base + "/export")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(new byte[] {7, 8}, MediaType.parseMediaType("application/zip")));
        server.expect(requestTo(base + "/export")).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThat(iot.purge(TENANT)).containsEntry("iot_devices", 2L).containsEntry("iot_telemetry", 9L);
        assertThatThrownBy(() -> iot.purge(TENANT)).isInstanceOf(RemoteServiceException.class);
        assertThatThrownBy(() -> iot.purge(TENANT)).isInstanceOf(RemoteServiceException.class);
        ByteArrayOutputStream read = new ByteArrayOutputStream();
        iot.export(TENANT, in -> in.transferTo(read));
        assertThat(read.toByteArray()).containsExactly(7, 8);
        assertThatThrownBy(() -> iot.export(TENANT, in -> { })).isInstanceOf(Exception.class);
    }

    // ------------------------------------------------------------ part satellite

    @Test
    void the_satellite_copy_keeps_iot_entries_and_refuses_anything_else() throws IOException {
        ByteArrayOutputStream ok = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(ok)) {
            zip.putNextEntry(new ZipEntry("db/iot-hub/"));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("db/iot-hub/iot_devices.json"));
            zip.write("[]".getBytes());
            zip.closeEntry();
        }
        ByteArrayOutputStream copied = new ByteArrayOutputStream();
        try (ZipOutputStream target = new ZipOutputStream(copied)) {
            SatellitePartAdapter.copyEntries(new ByteArrayInputStream(ok.toByteArray()), target);
        }
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(copied.toByteArray()))) {
            assertThat(in.getNextEntry().getName()).isEqualTo("db/iot-hub/iot_devices.json");
            assertThat(in.getNextEntry()).isNull();
        }

        for (String evil : List.of("db/iot-hub/../../evil", "db/api-core/app_users.json")) {
            ByteArrayOutputStream bad = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bad)) {
                zip.putNextEntry(new ZipEntry(evil));
                zip.closeEntry();
            }
            assertThatThrownBy(() -> SatellitePartAdapter.copyEntries(new ByteArrayInputStream(bad.toByteArray()),
                    new ZipOutputStream(new ByteArrayOutputStream()))).isInstanceOf(IOException.class);
        }
        assertThat(SatellitePartAdapter.unchecked(new IOException("x"))).hasMessageContaining("x");
    }

    @Test
    void the_satellite_writer_reports_an_unreadable_database() throws SQLException {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenThrow(new SQLException("down"));
        SatellitePartAdapter adapter = new SatellitePartAdapter(ds, mock(IotHubClient.class));
        assertThatThrownBy(() -> adapter.writerFor(TENANT).writeTo(new ByteArrayOutputStream()))
                .isInstanceOf(IOException.class).hasMessageContaining("down");
    }

    @Test
    void the_core_eraser_reports_an_unreachable_database() throws SQLException {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenThrow(new SQLException("down"));
        assertThatThrownBy(() -> new JdbcCoreData(ds).purge(TENANT)).isInstanceOf(RemoteServiceException.class);
    }

    // ------------------------------------------------------------ comptes

    private static DataSource accounts(String... ids) throws SQLException {
        DataSource ds = mock(DataSource.class);
        Connection c = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(ds.getConnection()).thenReturn(c);
        when(c.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
        Boolean[] more = new Boolean[ids.length];
        java.util.Arrays.fill(more, true);
        if (ids.length == 0) {
            when(rs.next()).thenReturn(false);
        } else {
            Boolean[] rest = java.util.Arrays.copyOf(more, ids.length);
            rest[ids.length - 1] = false;
            when(rs.next()).thenReturn(true, rest);
            when(rs.getString(1)).thenReturn(ids[0], java.util.Arrays.copyOfRange(ids, 1, ids.length));
        }
        return ds;
    }

    @Test
    void the_accounts_are_frozen_then_erased_and_counted() throws SQLException {
        IdentityProvider identity = mock(IdentityProvider.class);
        when(identity.erase("kc-1")).thenReturn(true);
        when(identity.erase("kc-2")).thenReturn(false);
        assertThat(new IdentityAccounts(accounts("kc-1", "kc-2"), identity).freeze(TENANT)).isEqualTo(2);
        verify(identity).setEnabled("kc-1", false);
        verify(identity).logout("kc-2");
        OffboardingPorts.AccountsErasure erased = new IdentityAccounts(accounts("kc-1", "kc-2"), identity)
                .erase(TENANT);
        assertThat(erased.deleted()).isEqualTo(1);
        assertThat(erased.alreadyAbsent()).isEqualTo(1);
        assertThat(new IdentityAccounts(accounts(), identity).freeze(TENANT)).isZero();

        DataSource down = mock(DataSource.class);
        when(down.getConnection()).thenThrow(new SQLException("down"));
        assertThatThrownBy(() -> new IdentityAccounts(down, identity).freeze(TENANT))
                .isInstanceOf(IllegalStateException.class);
    }

    // ------------------------------------------------------------ second facteur, acteur, journal, clients

    @Test
    void the_second_factor_is_read_from_acr_or_amr() {
        JwtSecondFactor factor = new JwtSecondFactor(true, List.of("gold", "mfa"), List.of("otp", "hwk"));
        authenticate(Map.of("acr", "GOLD"));
        assertThat(factor.presented()).isTrue();
        authenticate(Map.of("acr", "1", "amr", List.of("pwd", "otp")));
        assertThat(factor.presented()).isTrue();
        authenticate(Map.of("amr", "hwk"));
        assertThat(factor.presented()).isTrue();
        authenticate(Map.of("acr", "1"));
        assertThat(factor.presented()).isFalse();
        authenticate(Map.of("amr", List.of("pwd")));
        assertThat(factor.presented()).isFalse();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p"));
        assertThat(factor.presented()).isFalse();
        assertThat(new JwtSecondFactor(false, List.of(), List.of()).presented()).isTrue();
    }

    @Test
    void the_journal_maps_each_event_to_its_platform_action() {
        PlatformAuditService audit = mock(PlatformAuditService.class);
        PlatformJournalAdapter journal = new PlatformJournalAdapter(audit);
        journal.record(OffboardingPorts.OffboardingEvent.EXPORT_REQUESTED, TENANT, "s", null);
        journal.record(OffboardingPorts.OffboardingEvent.EXPORTED, TENANT, "s", "{}");
        journal.record(OffboardingPorts.OffboardingEvent.PURGE_STARTED, TENANT, "s", null);
        journal.record(OffboardingPorts.OffboardingEvent.PURGED, TENANT, "s", "{}");
        verify(audit).record(PlatformAuditAction.TENANT_EXPORT_REQUESTED, "TENANT", TENANT, TENANT, "s", null);
        verify(audit).record(PlatformAuditAction.TENANT_EXPORTED, "TENANT", TENANT, TENANT, "s", "{}");
        verify(audit).record(PlatformAuditAction.TENANT_PURGE_STARTED, "TENANT", TENANT, TENANT, "s", null);
        verify(audit).record(PlatformAuditAction.TENANT_PURGED, "TENANT", TENANT, TENANT, "s", "{}");
    }

    @Test
    void the_tenants_adapter_reads_and_deactivates_through_the_service() {
        TenantRepository repository = mock(TenantRepository.class);
        TenantService service = mock(TenantService.class);
        Tenant tenant = mock(Tenant.class);
        when(tenant.getId()).thenReturn(TENANT);
        when(tenant.getName()).thenReturn("Acme");
        when(tenant.getSlug()).thenReturn("acme");
        when(tenant.isActive()).thenReturn(true);
        when(repository.findById(TENANT)).thenReturn(Optional.of(tenant));
        TenantsAdapter adapter = new TenantsAdapter(repository, service);
        assertThat(adapter.find(TENANT)).contains(new OffboardingPorts.TenantFacts(TENANT, "Acme", "acme", true));
        adapter.deactivate(TENANT);
        verify(service).deactivate(TENANT);
    }

    // ------------------------------------------------------------ persistance

    @Test
    void the_repository_adapter_round_trips_an_offboarding() {
        OffboardingJpaRepository jpa = mock(OffboardingJpaRepository.class);
        ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());
        OffboardingRepositoryAdapter adapter = new OffboardingRepositoryAdapter(jpa, json);
        Map<Offboarding.Step, StepReport> steps = new LinkedHashMap<>();
        steps.put(Offboarding.Step.CORE, new StepReport(Map.of("app_users", 2L), "n", T0));
        Offboarding o = Offboarding.restore(UUID.randomUUID(), TENANT, "Acme", "acme", Offboarding.Status.PURGED,
                T0, UUID.randomUUID(), T0, T0, null, new ArchiveFacts("a", 1, 1, "m"), T0, UUID.randomUUID(),
                steps, T0, new ErasureCertificate(new byte[] {1}, "s", "e", "r", T0));
        when(jpa.findById(o.id())).thenReturn(Optional.empty());
        org.mockito.ArgumentCaptor<OffboardingJpaEntity> saved =
                org.mockito.ArgumentCaptor.forClass(OffboardingJpaEntity.class);
        adapter.save(o);
        verify(jpa).save(saved.capture());
        OffboardingJpaEntity e = saved.getValue();
        assertThat(e.getStatus()).isEqualTo("PURGED");
        assertThat(e.getCertificateSha256()).isEqualTo("s");
        when(jpa.findByTargetTenantId(TENANT)).thenReturn(Optional.of(e));
        Offboarding back = adapter.findByTenant(TENANT).orElseThrow();
        assertThat(back.archive()).isEqualTo(o.archive());
        assertThat(back.steps()).isEqualTo(o.steps());
        assertThat(back.certificate().pdf()).containsExactly(1);
        assertThat(back.status()).isEqualTo(Offboarding.Status.PURGED);

        Offboarding bare = Offboarding.requestExport(UUID.randomUUID(), TENANT, "Acme", null, null,
                java.time.Clock.systemUTC());
        when(jpa.findById(bare.id())).thenReturn(Optional.of(e));
        adapter.save(bare);
        assertThat(e.getArchiveJson()).isNull();
        assertThat(e.getStepsJson()).isNull();
        Offboarding bareBack = adapter.toDomain(e);
        assertThat(bareBack.steps()).isEmpty();
        assertThat(bareBack.archive()).isNull();

        e.setArchiveJson("{pas du json");
        assertThatThrownBy(() -> adapter.toDomain(e)).isInstanceOf(IllegalStateException.class);
        e.setArchiveJson(null);
        e.setStepsJson("{pas du json");
        assertThatThrownBy(() -> adapter.toDomain(e)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void the_repository_adapter_reports_an_unserialisable_value() throws Exception {
        ObjectMapper broken = mock(ObjectMapper.class);
        when(broken.writeValueAsString(any()))
                .thenThrow(new com.fasterxml.jackson.core.JsonProcessingException("x") { });
        OffboardingJpaRepository jpa = mock(OffboardingJpaRepository.class);
        Offboarding o = Offboarding.restore(UUID.randomUUID(), TENANT, "Acme", null,
                Offboarding.Status.EXPORT_READY, T0, null, T0, T0, null, new ArchiveFacts("a", 1, 1, "m"),
                null, null, null, null, null);
        when(jpa.findById(o.id())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> new OffboardingRepositoryAdapter(jpa, broken).save(o))
                .isInstanceOf(IllegalStateException.class);
    }

    // ------------------------------------------------------------ certificat

    @Test
    void the_certificate_states_what_was_erased_and_what_survives() throws IOException {
        Map<String, Map<String, Long>> counts = new LinkedHashMap<>();
        counts.put("QUALITY_ENGINE", Map.of("capa", 12L, "vide", 0L));
        counts.put("IOT_HUB", Map.of("iot_devices", 3L));
        counts.put("IDENTITY", Map.of("comptes supprimes", 4L));
        counts.put("CORE", Map.of("app_users", 4L));
        counts.put("AUTRE", Map.of());
        List<String> survivors = java.util.stream.IntStream.range(0, 40)
                .mapToObj(i -> "Les factures, conservees dix ans, survivent a l'effacement numero " + i
                        + " avec une phrase assez longue pour etre coupee en plusieurs lignes du document")
                .toList();
        OffboardingPorts.CertificateContent content = new OffboardingPorts.CertificateContent(TENANT, "Acmé ☃",
                "acme", T0, "a".repeat(64), "b".repeat(64), T0, T0, counts, null, T0.plusSeconds(86400 * 16),
                survivors);
        byte[] pdf = new PdfBoxCertificateRenderer().render(content);
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isGreaterThan(1);
            String text = new PDFTextStripper().getText(doc);
            assertThat(text).contains("Acmé ?").contains(TENANT.toString()).contains("capa : 12")
                    .doesNotContain("vide : 0").contains("iot_devices : 3").contains("17/12/2026")
                    .contains("Collection supprimee : -");
        }
        OffboardingPorts.CertificateContent withRag = new OffboardingPorts.CertificateContent(TENANT, "Acme", null,
                T0, "a", "b", T0, T0, Map.of(), "qualitos_col", T0, List.of());
        try (PDDocument doc = Loader.loadPDF(new PdfBoxCertificateRenderer().render(withRag))) {
            assertThat(new PDFTextStripper().getText(doc)).contains("qualitos_col");
        }
    }

    @Test
    void long_words_are_cut_and_unencodable_characters_replaced() {
        assertThat(PdfBoxCertificateRenderer.wrap("x".repeat(200))).hasSize(3);
        assertThat(PdfBoxCertificateRenderer.wrap("court")).containsExactly("court");
        PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        assertThat(PdfBoxCertificateRenderer.encodable(font, "é☃")).isEqualTo("é?");
    }
}
