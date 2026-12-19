package com.openlab.qualitos.quality.rls;

import com.openlab.qualitos.quality.common.TenantContext;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * La V201 sur un vrai moteur, avec l'isolation par la base active (ADR 0086,
 * ADR 0169) : la portée et le client concordent, une clé par fournisseur et par
 * portée, et un client ne lit que SA clé et celle de la plateforme.
 *
 * <p>Le dernier test DIT la limite assumée : la ligne de plateforme, sans client,
 * est une ligne partagée pour la politique RLS — une session de client peut, au
 * niveau de la base, la modifier. Ce n'est pas la base qui la protège, c'est le
 * code : aucune requête d'un client ne vise la portée PLATFORM.
 */
@Tag("migration")
class AiProviderKeysOnPostgresTest {

    private static final String APP = "qualitos_app";
    private static final String APP_PASSWORD = UUID.randomUUID().toString();
    private static final String NLQ = "qualitos_nlq_ro";
    private static final String NLQ_PASSWORD = UUID.randomUUID().toString();
    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final String INSERT = "INSERT INTO ai_provider_keys "
            + "(id, scope, tenant_id, provider, key_cipher, key_last4, updated_at, updated_by) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

    private static PostgreSQLContainer<?> postgres;
    private static Connection owner;

    @BeforeAll
    static void migrer() throws SQLException {
        assumeTrue(DockerClientFactory.instance().isDockerAvailable(),
                "Docker indisponible : la V201 reste non vérifiée sur cette machine");
        postgres = new PostgreSQLContainer<>("postgres:17-alpine");
        postgres.start();
        // Le compte du NLQ tel que le déploiement le crée AVANT les migrations
        // (infra/k8s/deps/10-postgres.yaml) : SELECT par défaut sur toute table neuve.
        try (Connection c = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
                postgres.getPassword()); Statement st = c.createStatement()) {
            st.execute("CREATE ROLE " + NLQ + " LOGIN PASSWORD '" + NLQ_PASSWORD + "'");
            st.execute("GRANT USAGE ON SCHEMA public TO " + NLQ);
            st.execute("ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO " + NLQ);
        }
        RlsProperties props = new RlsProperties();
        props.setEnabled(true);
        props.setAppUser(APP);
        props.setAppPassword(APP_PASSWORD);
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .callbacks(new RlsConfiguration.RlsCallback(props))
                .load()
                .migrate();
        owner = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    @AfterAll
    static void stop() throws SQLException {
        if (owner != null) owner.close();
        if (postgres != null) postgres.stop();
    }

    @BeforeEach
    void vider() throws SQLException {
        try (Statement st = owner.createStatement()) {
            st.execute("DELETE FROM ai_provider_keys");
        }
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    private static void inserer(Connection c, String scope, UUID tenant, String provider, String last4)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(INSERT)) {
            ps.setObject(1, UUID.randomUUID());
            ps.setString(2, scope);
            ps.setObject(3, tenant);
            ps.setString(4, provider);
            ps.setString(5, "chiffre-" + last4);
            ps.setString(6, last4);
            ps.setTimestamp(7, Timestamp.from(Instant.now()));
            ps.setObject(8, UUID.randomUUID());
            ps.executeUpdate();
        }
    }

    private static List<String> lus(javax.sql.DataSource ds) throws SQLException {
        List<String> out = new ArrayList<>();
        try (Connection c = ds.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT key_last4 FROM ai_provider_keys ORDER BY key_last4")) {
            while (rs.next()) out.add(rs.getString(1));
        }
        return out;
    }

    private static SingleConnectionDataSource appPool() {
        return new SingleConnectionDataSource(postgres.getJdbcUrl(), APP, APP_PASSWORD, true);
    }

    @Test
    @DisplayName("la portée et le client concordent, et le modèle local n'a pas de clé")
    void lesContraintes() {
        assertThatThrownBy(() -> inserer(owner, "PLATFORM", A, "mistral", "AAAA")).isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> inserer(owner, "TENANT", null, "mistral", "AAAA")).isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> inserer(owner, "GLOBAL", null, "mistral", "AAAA")).isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> inserer(owner, "PLATFORM", null, "ollama", "AAAA")).isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> inserer(owner, "PLATFORM", null, "openai", "AAAA")).isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> inserer(owner, "PLATFORM", null, "mistral", "AAA")).isInstanceOf(SQLException.class);
    }

    @Test
    @DisplayName("une clé par fournisseur pour la plateforme, et une par fournisseur pour chaque client")
    void lUnicite() throws SQLException {
        inserer(owner, "PLATFORM", null, "mistral", "PPPP");
        inserer(owner, "PLATFORM", null, "anthropic", "QQQQ");
        inserer(owner, "TENANT", A, "mistral", "AAAA");
        inserer(owner, "TENANT", B, "mistral", "BBBB");

        assertThatThrownBy(() -> inserer(owner, "PLATFORM", null, "mistral", "XXXX")).isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> inserer(owner, "TENANT", A, "mistral", "XXXX")).isInstanceOf(SQLException.class);
    }

    @Test
    @DisplayName("un client lit sa clé et celle de la plateforme, jamais celle d'un autre client")
    void lIsolation() throws SQLException {
        inserer(owner, "PLATFORM", null, "mistral", "PPPP");
        inserer(owner, "TENANT", A, "mistral", "AAAA");
        inserer(owner, "TENANT", B, "mistral", "BBBB");

        try (SingleConnectionDataSource pool = appPool()) {
            TenantAwareDataSource ds = new TenantAwareDataSource(pool);
            TenantContext.setTenantId(A.toString());
            assertThat(lus(ds)).containsExactly("AAAA", "PPPP");
            TenantContext.setTenantId(B.toString());
            assertThat(lus(ds)).containsExactly("BBBB", "PPPP");

            TenantContext.setTenantId(A.toString());
            try (Connection c = ds.getConnection()) {
                assertThatThrownBy(() -> inserer(c, "TENANT", B, "anthropic", "XXXX"))
                        .hasMessageContaining("row-level security");
                try (Statement st = c.createStatement()) {
                    assertThat(st.executeUpdate("DELETE FROM ai_provider_keys WHERE tenant_id = '" + B + "'"))
                            .isZero();
                }
            }
        }
    }

    @Test
    @DisplayName("limite assumée : la ligne de plateforme est partagée pour la RLS, le code la protège")
    void laLigneDePlateformeEstPartageePourLaBase() throws SQLException {
        inserer(owner, "PLATFORM", null, "mistral", "PPPP");

        try (SingleConnectionDataSource pool = appPool()) {
            TenantContext.setTenantId(A.toString());
            try (Connection c = new TenantAwareDataSource(pool).getConnection(); Statement st = c.createStatement()) {
                assertThat(st.executeUpdate(
                        "UPDATE ai_provider_keys SET key_last4 = 'ZZZZ' WHERE scope = 'PLATFORM'")).isEqualTo(1);
            }
        }
    }

    @Test
    @DisplayName("le compte en lecture seule du NLQ lit les autres tables, pas celle des clés")
    void leNlqNeLitPasLesCles() throws SQLException {
        try (Connection nlq = DriverManager.getConnection(postgres.getJdbcUrl(), NLQ, NLQ_PASSWORD);
             Statement st = nlq.createStatement()) {
            try (ResultSet rs = st.executeQuery("SELECT count(*) FROM tenant_ai_policy")) {
                assertThat(rs.next()).isTrue();
            }
            assertThatThrownBy(() -> st.executeQuery("SELECT key_cipher FROM ai_provider_keys"))
                    .hasMessageContaining("permission denied");
        }
    }
}
