package com.openlab.qualitos.iot.offboarding.infrastructure;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Export et effacement d'un client sur la vraie base du hub IoT, migrations
 * comprises : deux clients, on efface l'un, l'autre reste entier.
 *
 * <p>L'image est un PostgreSQL sans TimescaleDB : la migration V2 ne crée alors
 * pas l'agrégat horaire, et la purge doit le dire ({@code aggregateRefreshed}
 * faux) plutôt que prétendre l'avoir recalculé.
 */
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class JdbcIotTenantDataOnPostgresTest {

    private static final UUID A = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final UUID B = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000002");

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    private static PGSimpleDataSource dataSource;

    @BeforeAll
    static void migrateAndSeed() throws SQLException {
        POSTGRES.start();
        dataSource = new PGSimpleDataSource();
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            seed(st, A, 2, 5);
            seed(st, B, 1, 3);
        }
    }

    private static void seed(Statement st, UUID tenant, int devices, int pointsPerDevice) throws SQLException {
        for (int d = 0; d < devices; d++) {
            UUID device = UUID.randomUUID();
            st.execute("INSERT INTO iot_devices (id, tenant_id, code, name, type, protocol, provisioned_at) VALUES ('"
                    + device + "', '" + tenant + "', 'D" + d + "', 'Capteur " + d + "', 'SENSOR_GENERIC', 'MQTT', now())");
            for (int p = 0; p < pointsPerDevice; p++) {
                st.execute("INSERT INTO iot_telemetry (id, tenant_id, device_id, metric, value_double, recorded_at)"
                        + " VALUES ('" + UUID.randomUUID() + "', '" + tenant + "', '" + device
                        + "', 'temp', " + p + ", now() - interval '" + p + " minutes')");
            }
        }
    }

    @Test
    void export_holds_one_json_file_per_table_with_only_the_tenant_rows() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        new JdbcIotTenantData(dataSource).writeExport(B, out);

        Map<String, String> entries = unzip(out.toByteArray());
        assertThat(entries).containsOnlyKeys("db/iot-hub/iot_devices.json", "db/iot-hub/iot_telemetry.json");
        assertThat(entries.get("db/iot-hub/iot_devices.json")).contains(B.toString()).doesNotContain(A.toString());
        assertThat(entries.get("db/iot-hub/iot_telemetry.json").split("\"metric\"", -1)).hasSize(4);
    }

    @Test
    void purge_erases_one_tenant_leaves_the_other_and_is_idempotent() throws SQLException {
        JdbcIotTenantData data = new JdbcIotTenantData(dataSource);

        Map<String, Long> first = data.erase(A);
        Map<String, Long> second = data.erase(A);

        assertThat(first).containsEntry("iot_devices", 2L).containsEntry("iot_telemetry", 10L);
        assertThat(second.values()).allMatch(n -> n == 0L);
        assertThat(data.refreshAggregates()).isFalse();
        assertThat(count("SELECT count(*) FROM iot_telemetry WHERE tenant_id = '" + A + "'")).isZero();
        assertThat(count("SELECT count(*) FROM iot_devices WHERE tenant_id = '" + B + "'")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM iot_telemetry WHERE tenant_id = '" + B + "'")).isEqualTo(3);
    }

    private static long count(String sql) throws SQLException {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static Map<String, String> unzip(byte[] zip) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                entries.put(e.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return entries;
    }
}
