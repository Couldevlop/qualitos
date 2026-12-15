package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.crypto.domain.model.SignatureAlgorithm;
import com.openlab.qualitos.crypto.domain.model.SignatureEnvelope;
import com.openlab.qualitos.footprint.Footprint;
import com.openlab.qualitos.footprint.TableScope;
import com.openlab.qualitos.quality.nonconformity.storage.InMemoryObjectStorage;
import com.openlab.qualitos.quality.offboarding.application.OffboardingPorts;
import com.openlab.qualitos.quality.offboarding.domain.ExportReceipt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Fin de contrat sur le vrai schéma, migré par Flyway : l'empreinte d'un client
 * se planifie sur toutes les tables du moteur, l'effacement emporte ses lignes et
 * sa piste d'audit sans toucher un voisin, la piste reste inaltérable hors d'une
 * fin de contrat engagée, et l'archive ne contient que le client désigné.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class OffboardingOnPostgresTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void onTheRealServer(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
        registry.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registry.add("spring.flyway.user", POSTGRES::getUsername);
        registry.add("spring.flyway.password", POSTGRES::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> "http://localhost:9999/realms/test");
    }

    @Autowired DataSource dataSource;

    private UUID a;
    private UUID b;
    private UUID platformStandard;
    private final Map<UUID, UUID> diagramOf = new HashMap<>();
    private final Map<UUID, UUID> standardOf = new HashMap<>();

    @BeforeEach
    void twoTenantsAndAPlatformStandard() throws SQLException {
        a = UUID.randomUUID();
        b = UUID.randomUUID();
        for (UUID t : List.of(a, b)) {
            UUID diagram = UUID.randomUUID();
            diagramOf.put(t, diagram);
            update("INSERT INTO ishikawa_diagrams (id, tenant_id, problem_statement, owner_id, mode, status, "
                    + "created_at, updated_at) VALUES (?, ?, 'fuite', ?, 'SIX_M', 'DRAFT', now(), now())",
                    diagram, t, UUID.randomUUID());
            update("INSERT INTO ishikawa_causes (id, diagram_id, category, label, created_at, updated_at) "
                    + "VALUES (?, ?, 'METHODS', 'joint', now(), now())", UUID.randomUUID(), diagram);
            UUID standard = UUID.randomUUID();
            standardOf.put(t, standard);
            update("INSERT INTO standards (id, code, full_name, current_version, owner_tenant_id, created_at, "
                    + "updated_at) VALUES (?, ?, 'Référentiel maison', '1', ?, now(), now())",
                    standard, "MAISON-" + standard, t);
            update("INSERT INTO audit_event_counters (tenant_id, last_sequence_no) VALUES (?, 1)", t);
            update("INSERT INTO audit_events (id, tenant_id, sequence_no, occurred_at, recorded_at, actor_type, "
                    + "action, resource_type, integrity_hash) VALUES (?, ?, 1, now(), now(), 'USER', 'ishikawa.created', "
                    + "'ishikawa', ?)", UUID.randomUUID(), t, hex(t, 'e'));
            update("INSERT INTO anchor_receipts (id, tenant_id, seq_no, merkle_root, prev_receipt_hash, "
                    + "receipt_hash, signature, signed_at, created_at) VALUES (?, ?, 1, ?, ?, ?, 'sig', now(), now())",
                    UUID.randomUUID(), t, hex(t, '1'), "0".repeat(64), hex(t, '2'));
        }
        platformStandard = UUID.randomUUID();
        update("INSERT INTO standards (id, code, full_name, current_version, created_at, updated_at) "
                + "VALUES (?, ?, 'Norme publiée', '2015', now(), now())", platformStandard, "ISO-" + platformStandard);
    }

    /** Ce que la levée exige : un export abouti depuis trente jours et un effacement en cours. */
    private void contractEndUnderErasure(UUID tenant) throws SQLException {
        update("INSERT INTO tenant_offboarding_jobs (id, target_tenant_id, kind, status, actor, started_at, "
                + "finished_at) VALUES (?, ?, 'EXPORT', 'DONE', 'editeur', now() - interval '31 days', "
                + "now() - interval '31 days')", UUID.randomUUID(), tenant);
        update("INSERT INTO tenant_offboarding_jobs (id, target_tenant_id, kind, status, actor, started_at) "
                + "VALUES (?, ?, 'PURGE', 'RUNNING', 'editeur', now())", UUID.randomUUID(), tenant);
    }

    @Test
    void the_footprint_plans_on_the_whole_engine_schema() throws SQLException {
        try (Connection c = dataSource.getConnection()) {
            Footprint footprint = QualityEngineFootprint.plan(c);

            assertThat(footprint.tables()).extracting(TableScope::table)
                    .contains("ishikawa_diagrams", "ishikawa_causes", "standards", "audit_events")
                    .doesNotContain("tenant_offboarding_jobs");
        }
    }

    @Test
    void the_erasure_takes_the_tenant_and_its_audit_trail_and_nothing_else() throws SQLException {
        contractEndUnderErasure(a);

        OffboardingPorts.DataErasure erased = new JdbcTenantDataEraser(dataSource).erase(a, "editeur");

        assertThat(erased.deletedRows()).containsEntry("ishikawa_diagrams", 1L).containsEntry("ishikawa_causes", 1L)
                .containsEntry("standards", 1L);
        assertThat(erased.auditTrail().events()).isEqualTo(1);
        assertThat(erased.auditTrail().counters()).isEqualTo(1);
        assertThat(erased.auditTrail().anchorReceipts()).isEqualTo(1);
        for (String table : List.of("ishikawa_diagrams", "audit_events", "audit_event_counters", "anchor_receipts")) {
            assertThat(count("SELECT count(*) FROM " + table + " WHERE tenant_id = ?", a)).as(table).isZero();
            assertThat(count("SELECT count(*) FROM " + table + " WHERE tenant_id = ?", b)).as(table).isEqualTo(1);
        }
        assertThat(count("SELECT count(*) FROM ishikawa_causes WHERE diagram_id = ?", diagramOf.get(b))).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM standards WHERE id = ?", standardOf.get(b))).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM standards WHERE id = ?", platformStandard)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_guard.audit_trail_erasures WHERE target_tenant_id = ? "
                + "AND events_deleted = 1 AND counters_deleted = 1 AND receipts_deleted = 1", a)).isEqualTo(1);

        OffboardingPorts.DataErasure again = new JdbcTenantDataEraser(dataSource).erase(a, "editeur");
        assertThat(again.deletedRows().values()).allMatch(n -> n == 0L);
        assertThat(again.auditTrail().events()).isZero();
    }

    @Test
    void without_a_contract_end_under_erasure_nothing_is_erased() throws SQLException {
        assertThatThrownBy(() -> new JdbcTenantDataEraser(dataSource).erase(a, "editeur"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(count("SELECT count(*) FROM ishikawa_diagrams WHERE tenant_id = ?", a)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_events WHERE tenant_id = ?", a)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_guard.audit_trail_erasures WHERE target_tenant_id = ?", a))
                .isZero();
    }

    @Test
    void outside_the_contract_end_the_audit_trail_stays_unalterable() throws SQLException {
        contractEndUnderErasure(a);
        new JdbcTenantDataEraser(dataSource).erase(a, "editeur");

        assertThatThrownBy(() -> update("DELETE FROM audit_events WHERE tenant_id = ?", b))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> update("DELETE FROM audit_event_counters WHERE tenant_id = ?", b))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> update("UPDATE anchor_receipts SET signature = 'x' WHERE tenant_id = ?", b))
                .isInstanceOf(SQLException.class);
        assertThat(count("SELECT count(*) FROM audit_events WHERE tenant_id = ?", b)).isEqualTo(1);
    }

    @Test
    void the_archive_holds_only_the_designated_tenant_with_a_complete_manifest() throws Exception {
        InMemoryObjectStorage storage = new InMemoryObjectStorage();
        storage.put("tenants/" + b + "/nc/plain.txt", "text/plain", "en clair".getBytes(StandardCharsets.UTF_8));
        storage.put("tenants/" + b + "/nc/packed.txt", "text/plain", "gzip", gzip("compressé"));
        storage.put("tenants/" + a + "/nc/other.txt", "text/plain", "voisin".getBytes(StandardCharsets.UTF_8));
        HybridSignatureService signer = mock(HybridSignatureService.class);
        when(signer.sign(eq("audit-report"), any())).thenReturn(new SignatureEnvelope(
                SignatureEnvelope.CURRENT_VERSION, "hybrid", "k1", Instant.now(),
                List.of(new SignatureEnvelope.Part(SignatureAlgorithm.ED25519, new byte[] {1}, new byte[] {2}))));
        ObjectMapper json = new ObjectMapper();
        Path part = satellitePart(Map.of("db/api-core/app_users.json", "[{\"id\":1}]"));
        try {
            ExportReceipt receipt = new ZipTenantArchiveAdapter(dataSource, storage, signer, json)
                    .build(b, part, Instant.parse("2026-12-15T09:00:00Z"));

            assertThat(receipt.archiveKey()).startsWith("offboarding/" + b + "/");
            byte[] archive = storage.get(receipt.archiveKey()).content();
            assertThat(ZipTenantArchiveAdapter.sha256(archive)).isEqualTo(receipt.archiveSha256());
            Map<String, byte[]> entries = unzip(archive);

            assertThat(entries).containsKeys("manifest.json", "manifest.sig.json", "LISEZMOI.txt",
                    "db/api-core/app_users.json", "files/nc/plain.txt", "files/nc/packed.txt",
                    "db/quality-engine/ishikawa_diagrams.json", "db/quality-engine/standards.json");
            assertThat(entries.keySet()).noneMatch(k -> k.contains("other.txt"));
            assertThat(new String(entries.get("files/nc/packed.txt"), StandardCharsets.UTF_8)).isEqualTo("compressé");
            String diagrams = new String(entries.get("db/quality-engine/ishikawa_diagrams.json"),
                    StandardCharsets.UTF_8);
            assertThat(diagrams).contains(diagramOf.get(b).toString()).doesNotContain(diagramOf.get(a).toString());
            String standards = new String(entries.get("db/quality-engine/standards.json"), StandardCharsets.UTF_8);
            assertThat(standards).contains(standardOf.get(b).toString())
                    .doesNotContain(standardOf.get(a).toString()).doesNotContain(platformStandard.toString());

            JsonNode manifest = json.readTree(entries.get("manifest.json"));
            assertThat(ZipTenantArchiveAdapter.sha256(entries.get("manifest.json")))
                    .isEqualTo(receipt.manifestSha256());
            assertThat(manifest.get("tenantId").asText()).isEqualTo(b.toString());
            assertThat(manifest.get("files")).hasSize(receipt.fileCount());
            for (JsonNode f : manifest.get("files")) {
                byte[] content = entries.get(f.get("path").asText());
                assertThat(content).as(f.get("path").asText()).isNotNull();
                assertThat(ZipTenantArchiveAdapter.sha256(content)).isEqualTo(f.get("sha256").asText());
                assertThat((long) content.length).isEqualTo(f.get("sizeBytes").asLong());
            }
            JsonNode sig = json.readTree(entries.get("manifest.sig.json"));
            assertThat(sig.get("manifestSha256").asText()).isEqualTo(receipt.manifestSha256());
            assertThat(sig.get("signatures")).hasSize(1);
        } finally {
            Files.deleteIfExists(part);
        }
    }

    @Test
    void a_satellite_entry_escaping_its_folder_is_refused() throws Exception {
        Path part = satellitePart(Map.of("../evil", "x"));
        try {
            assertThatThrownBy(() -> new ZipTenantArchiveAdapter(dataSource, new InMemoryObjectStorage(),
                    mock(HybridSignatureService.class), new ObjectMapper()).build(b, part, Instant.now()))
                    .isInstanceOf(IllegalArgumentException.class);
        } finally {
            Files.deleteIfExists(part);
        }
    }

    // ------------------------------------------------------------ outils

    private void update(String sql, Object... params) throws SQLException {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            ps.executeUpdate();
        }
    }

    private long count(String sql, Object param) throws SQLException {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static byte[] gzip(String text) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            gz.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return out.toByteArray();
    }

    private static Path satellitePart(Map<String, String> entries) throws Exception {
        Path part = Files.createTempFile("satellite-", ".zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(part))) {
            for (Map.Entry<String, String> e : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return part;
    }

    private static Map<String, byte[]> unzip(byte[] archive) throws Exception {
        Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(archive))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                entries.put(e.getName(), in.readAllBytes());
            }
        }
        return entries;
    }

    /** Une empreinte de 64 caractères propre au client : les colonnes d'empreinte sont uniques. */
    private static String hex(UUID tenant, char salt) {
        String h = tenant.toString().replace("-", "");
        return (salt + h + h).substring(0, 64);
    }
}
