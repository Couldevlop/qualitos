package com.openlab.qualitos.core.migration;

import com.openlab.qualitos.core.offboarding.infrastructure.IotHubClient;
import com.openlab.qualitos.core.offboarding.infrastructure.JdbcCoreData;
import com.openlab.qualitos.core.offboarding.infrastructure.SatellitePartAdapter;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;

/**
 * La part d'api-core de la fin de contrat, sur les VRAIES migrations : ce qui
 * s'efface, ce qui reste (factures, lignes, profil de facturation, fiche du
 * client), et que l'autre client n'est pas touché. Le serveur est partagé :
 * chaque banc ne compte que ses propres clients.
 */
@Tag("migration")
class OffboardingCoreDataOnPostgresTest {

    private static Connection connection;
    private static PGSimpleDataSource dataSource;

    @BeforeAll
    static void connect() throws SQLException {
        assumeTrue(MigrationPostgres.dockerAvailable(),
                "Docker indisponible : l'effacement d'api-core reste non verifie sur cette machine");
        connection = MigrationPostgres.connect();
        dataSource = new PGSimpleDataSource();
        dataSource.setUrl(MigrationPostgres.jdbcUrl());
        dataSource.setUser(MigrationPostgres.username());
        dataSource.setPassword(MigrationPostgres.password());
    }

    @AfterAll
    static void close() throws SQLException {
        if (connection != null) connection.close();
    }

    private static void update(String sql, Object... args) throws SQLException {
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                st.setObject(i + 1, args[i]);
            }
            st.executeUpdate();
        }
    }

    private static long count(String sql, UUID tenant) throws SQLException {
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setObject(1, tenant);
            try (ResultSet rs = st.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    /** Un client complet : comptes et rôles, modules, abonnement, logo, profil, facture et ligne. */
    private static UUID seed() throws SQLException {
        UUID t = UUID.randomUUID();
        String slug = "fin-" + t.toString().substring(0, 8);
        update("INSERT INTO tenants (id, slug, name) VALUES (?, ?, ?)", t, slug, "Client " + slug);
        UUID user = UUID.randomUUID();
        update("INSERT INTO app_users (id, tenant_id, keycloak_id, email) VALUES (?, ?, ?, ?)", user, t,
                UUID.randomUUID().toString(), slug + "@acme.example");
        update("INSERT INTO app_user_roles (user_id, role) VALUES (?, 'quality_manager')", user);
        update("INSERT INTO tenant_modules (id, tenant_id, module_name) VALUES (?, ?, 'pdca')", UUID.randomUUID(), t);
        update("INSERT INTO tenant_logos (tenant_id, content_type, size_bytes, sha256, content) "
                + "VALUES (?, 'image/png', 3, ?, ?)", t, "a".repeat(64), new byte[] {1, 2, 3});
        update("INSERT INTO billing_profiles (id, tenant_id, legal_name, address_line1, postal_code, city, "
                + "country_code, billing_email, currency, created_at, updated_at) VALUES (?, ?, 'Acme SAS', "
                + "'1 rue', '75001', 'Paris', 'FR', 'billing@acme.example', 'EUR', now(), now())",
                UUID.randomUUID(), t);
        UUID invoice = UUID.randomUUID();
        int number = ThreadLocalRandom.current().nextInt(100000, 999999);
        update("INSERT INTO invoices (id, tenant_id, number, fiscal_year, period_year, period_month, currency, "
                + "total_cents, issued_at, issued_by) VALUES (?, ?, ?, 2026, 2026, 11, 'EUR', 1000, now(), ?)",
                invoice, t, "FA-2026-" + number, UUID.randomUUID());
        update("INSERT INTO invoice_lines (id, invoice_id, subscription_id, line_no, module_code, billing_tier, "
                + "period, quantity, unit_amount_cents, line_total_cents) VALUES (?, ?, ?, 1, 'pdca', 'STANDARD', "
                + "'MONTHLY', 1, 1000, 1000)", UUID.randomUUID(), invoice, UUID.randomUUID());
        return t;
    }

    private static Map<String, Long> footprint(UUID t) throws SQLException {
        Map<String, Long> m = new HashMap<>();
        m.put("app_users", count("SELECT count(*) FROM app_users WHERE tenant_id = ?", t));
        m.put("app_user_roles", count("SELECT count(*) FROM app_user_roles r JOIN app_users u ON u.id = r.user_id "
                + "WHERE u.tenant_id = ?", t));
        m.put("tenant_modules", count("SELECT count(*) FROM tenant_modules WHERE tenant_id = ?", t));
        m.put("tenant_logos", count("SELECT count(*) FROM tenant_logos WHERE tenant_id = ?", t));
        m.put("billing_profiles", count("SELECT count(*) FROM billing_profiles WHERE tenant_id = ?", t));
        m.put("invoices", count("SELECT count(*) FROM invoices WHERE tenant_id = ?", t));
        m.put("invoice_lines", count("SELECT count(*) FROM invoice_lines l JOIN invoices i ON i.id = l.invoice_id "
                + "WHERE i.tenant_id = ?", t));
        m.put("tenants", count("SELECT count(*) FROM tenants WHERE id = ?", t));
        return m;
    }

    @Test
    void the_purge_takes_the_tenant_data_keeps_its_invoices_and_leaves_the_other_tenant_alone() throws Exception {
        UUID erased = seed();
        UUID other = seed();
        Map<String, Long> before = footprint(other);

        Map<String, Long> rows = new JdbcCoreData(dataSource).purge(erased);

        assertThat(rows).containsEntry("app_users", 1L).containsEntry("app_user_roles", 1L)
                .containsEntry("tenant_modules", 1L).containsEntry("tenant_logos", 1L)
                .doesNotContainKeys("invoices", "invoice_lines", "billing_profiles", "tenants");
        Map<String, Long> after = footprint(erased);
        assertThat(after).containsEntry("app_users", 0L).containsEntry("app_user_roles", 0L)
                .containsEntry("tenant_modules", 0L).containsEntry("tenant_logos", 0L)
                .containsEntry("billing_profiles", 1L).containsEntry("invoices", 1L)
                .containsEntry("invoice_lines", 1L).containsEntry("tenants", 1L);
        assertThat(footprint(other)).isEqualTo(before);

        assertThat(new JdbcCoreData(dataSource).purge(erased).values()).allMatch(n -> n == 0L);
    }

    @Test
    void the_satellite_part_holds_only_the_designated_tenant() throws Exception {
        UUID designated = seed();
        UUID other = seed();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new SatellitePartAdapter(dataSource, mock(IotHubClient.class)).writerFor(designated).writeTo(out);

        Map<String, String> entries = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                entries.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.ISO_8859_1));
            }
        }
        assertThat(entries).containsKeys("db/api-core/app_users.json", "db/api-core/invoices.json",
                "db/api-core/invoice_lines.json", "db/api-core/tenants.json", "logo/logo.png");
        assertThat(entries.get("db/api-core/tenants.json")).contains(designated.toString())
                .doesNotContain(other.toString());
        assertThat(entries.get("db/api-core/app_users.json")).contains(designated.toString())
                .doesNotContain(other.toString());
        assertThat(entries.get("logo/logo.png").getBytes(StandardCharsets.ISO_8859_1)).containsExactly(1, 2, 3);
    }
}
