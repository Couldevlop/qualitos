package com.openlab.qualitos.core.offboarding.infrastructure;

import com.openlab.qualitos.footprint.FootprintExporter;
import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;

import javax.sql.DataSource;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * La part d'export qui ne vit pas au moteur, écrite au fil de l'eau en ZIP :
 * {@code db/api-core/<table>.json} (empreinte du client et fiche
 * {@code tenants}), {@code logo/logo.<ext>}, et la part du hub IoT
 * ({@code db/iot-hub/...}) recopiée entrée par entrée.
 */
public class SatellitePartAdapter implements OffboardingPorts.SatellitePart {

    private static final Map<String, String> LOGO_EXT = Map.of(
            "image/png", "png", "image/jpeg", "jpg", "image/svg+xml", "svg", "image/webp", "webp");

    private final DataSource dataSource;
    private final IotHubClient iot;

    public SatellitePartAdapter(DataSource dataSource, IotHubClient iot) {
        this.dataSource = dataSource;
        this.iot = iot;
    }

    @Override
    public OffboardingPorts.PartWriter writerFor(UUID tenantId) {
        return out -> {
            ZipOutputStream zip = new ZipOutputStream(new NonClosing(out));
            writeCore(tenantId, zip);
            iot.export(tenantId, in -> copyEntries(in, zip));
            zip.finish();
            zip.flush();
        };
    }

    void writeCore(UUID tenantId, ZipOutputStream zip) throws IOException {
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            c.setReadOnly(true);
            try {
                FootprintExporter.export(c, CoreFootprint.plan(c), tenantId.toString(),
                        new FootprintExporter.TableSink() {
                            @Override
                            public Writer begin(String table) throws IOException {
                                zip.putNextEntry(new ZipEntry("db/api-core/" + table + ".json"));
                                return new OutputStreamWriter(new NonClosing(zip), StandardCharsets.UTF_8);
                            }

                            @Override
                            public void end(String table, long rows) throws IOException {
                                zip.closeEntry();
                            }
                        });
                writeQuery(c, zip, "db/api-core/tenants.json",
                        "SELECT row_to_json(t)::text FROM tenants t WHERE t.id = CAST(? AS uuid)", tenantId);
                writeLogo(c, zip, tenantId);
            } finally {
                c.rollback();
            }
        } catch (SQLException e) {
            throw new IOException("lecture des données d'api-core impossible : " + e.getMessage(), e);
        }
    }

    private static void writeQuery(Connection c, ZipOutputStream zip, String entry, String sql, UUID tenantId)
            throws SQLException, IOException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, tenantId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                zip.putNextEntry(new ZipEntry(entry));
                StringBuilder body = new StringBuilder("[");
                boolean first = true;
                while (rs.next()) {
                    body.append(first ? "\n" : ",\n").append(rs.getString(1));
                    first = false;
                }
                body.append(first ? "]\n" : "\n]\n");
                zip.write(body.toString().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
    }

    private static void writeLogo(Connection c, ZipOutputStream zip, UUID tenantId) throws SQLException, IOException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT content_type, content FROM tenant_logos WHERE tenant_id = CAST(? AS uuid)")) {
            ps.setString(1, tenantId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String ext = LOGO_EXT.getOrDefault(rs.getString(1), "bin");
                    zip.putNextEntry(new ZipEntry("logo/logo." + ext));
                    zip.write(rs.getBytes(2));
                    zip.closeEntry();
                }
            }
        }
    }

    static void copyEntries(InputStream in, ZipOutputStream zip) throws IOException {
        ZipInputStream part = new ZipInputStream(in);
        ZipEntry entry;
        while ((entry = part.getNextEntry()) != null) {
            if (entry.isDirectory()) {
                continue;
            }
            if (!entry.getName().matches("db/iot-hub/[A-Za-z0-9._-]+")) {
                throw new IOException("entrée inattendue dans la part du hub IoT : " + entry.getName());
            }
            zip.putNextEntry(new ZipEntry(entry.getName()));
            part.transferTo(zip);
            zip.closeEntry();
        }
    }

    /** Laisse le flux sous-jacent ouvert : le ZIP et la requête se ferment ailleurs. */
    static final class NonClosing extends FilterOutputStream {
        NonClosing(OutputStream out) {
            super(out);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
        }

        @Override
        public void close() throws IOException {
            flush();
        }
    }

    static UncheckedIOException unchecked(IOException e) {
        return new UncheckedIOException(e);
    }
}
