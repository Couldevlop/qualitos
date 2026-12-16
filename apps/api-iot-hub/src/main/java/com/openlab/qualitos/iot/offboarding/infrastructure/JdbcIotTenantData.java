package com.openlab.qualitos.iot.offboarding.infrastructure;

import com.openlab.qualitos.footprint.Footprint;
import com.openlab.qualitos.footprint.FootprintEraser;
import com.openlab.qualitos.footprint.FootprintExporter;
import com.openlab.qualitos.footprint.FootprintPlanner;
import com.openlab.qualitos.footprint.FootprintRules;
import com.openlab.qualitos.footprint.PostgresCatalogReader;
import com.openlab.qualitos.iot.offboarding.application.IotTenantDataPort;
import com.openlab.qualitos.iot.offboarding.application.OffboardingFailedException;
import com.openlab.qualitos.iot.offboarding.domain.ExportLayout;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Réalise {@link IotTenantDataPort} sur la base du hub IoT, avec l'empreinte
 * partagée ({@code libs/tenant-footprint}) : tables découvertes dans le
 * catalogue, jamais listées à la main.
 *
 * <p>L'agrégat horaire {@value #AGGREGATE} (migration V2) est une vue
 * matérialisée TimescaleDB : le catalogue des tables ne la voit pas. Elle est
 * donc exportée à part quand elle existe, et recalculée après l'effacement —
 * le recalcul ne peut pas tourner dans une transaction, d'où une connexion en
 * validation automatique.
 */
public class JdbcIotTenantData implements IotTenantDataPort {

    static final String AGGREGATE = "iot_telemetry_hourly";

    private static final String AGGREGATE_EXISTS =
            "SELECT to_regclass('public." + AGGREGATE + "') IS NOT NULL";
    private static final String AGGREGATE_ROWS =
            "SELECT row_to_json(h)::text FROM " + AGGREGATE + " h WHERE h.tenant_id = CAST(? AS uuid) ORDER BY 1";
    private static final String REFRESH =
            "CALL refresh_continuous_aggregate('" + AGGREGATE + "', NULL, NULL)";

    private final DataSource dataSource;

    public JdbcIotTenantData(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void writeExport(UUID tenantId, OutputStream out) {
        String tenant = tenantId.toString();
        ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8);
        Writer writer = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            c.setReadOnly(true);
            try {
                FootprintExporter.export(c, footprint(c), tenant, new FootprintExporter.TableSink() {
                    @Override
                    public Writer begin(String table) throws IOException {
                        zip.putNextEntry(new ZipEntry(ExportLayout.entryFor(table)));
                        return writer;
                    }

                    @Override
                    public void end(String table, long rows) throws IOException {
                        writer.flush();
                        zip.closeEntry();
                    }
                });
                if (aggregateExists(c)) {
                    writeAggregate(c, tenant, zip, writer);
                }
            } finally {
                c.rollback();
            }
            zip.finish();
        } catch (SQLException | IOException | UncheckedIOException e) {
            throw new OffboardingFailedException("export des données IoT du client " + tenantId + " interrompu", e);
        }
    }

    @Override
    public Map<String, Long> erase(UUID tenantId) {
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            try {
                Map<String, Long> deleted = FootprintEraser.erase(c, footprint(c), tenantId.toString());
                c.commit();
                return deleted;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            throw new OffboardingFailedException("effacement des données IoT du client " + tenantId + " annulé", e);
        }
    }

    @Override
    public boolean refreshAggregates() {
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(true);
            if (!aggregateExists(c)) {
                return false;
            }
            try (Statement st = c.createStatement()) {
                st.execute(REFRESH);
            }
            return true;
        } catch (SQLException e) {
            throw new OffboardingFailedException("recalcul de l'agrégat " + AGGREGATE + " impossible", e);
        }
    }

    private static Footprint footprint(Connection c) throws SQLException {
        return FootprintPlanner.plan(PostgresCatalogReader.read(c, "public"), FootprintRules.none());
    }

    private static boolean aggregateExists(Connection c) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(AGGREGATE_EXISTS)) {
            rs.next();
            return rs.getBoolean(1);
        }
    }

    private static void writeAggregate(Connection c, String tenant, ZipOutputStream zip, Writer writer)
            throws SQLException, IOException {
        try (PreparedStatement ps = c.prepareStatement(AGGREGATE_ROWS)) {
            ps.setFetchSize(500);
            ps.setString(1, tenant);
            try (ResultSet rs = ps.executeQuery()) {
                zip.putNextEntry(new ZipEntry(ExportLayout.entryFor(AGGREGATE)));
                long rows = 0;
                writer.write("[");
                while (rs.next()) {
                    writer.write(rows == 0 ? "\n" : ",\n");
                    writer.write(rs.getString(1));
                    rows++;
                }
                writer.write(rows == 0 ? "]\n" : "\n]\n");
                writer.flush();
                zip.closeEntry();
            }
        }
    }
}
