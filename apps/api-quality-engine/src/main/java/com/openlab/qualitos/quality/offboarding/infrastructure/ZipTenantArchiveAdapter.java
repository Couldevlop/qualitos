package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.crypto.domain.model.SignatureEnvelope;
import com.openlab.qualitos.footprint.FootprintExporter;
import com.openlab.qualitos.quality.common.TenantScope;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.offboarding.application.OffboardingPorts;
import com.openlab.qualitos.quality.offboarding.application.OffboardingService;
import com.openlab.qualitos.quality.offboarding.domain.ExportReceipt;

import javax.sql.DataSource;
import java.io.BufferedOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Construit l'archive de fin de contrat d'un client, au fil de l'eau, dans un
 * fichier temporaire, puis la dépose au stockage objet sous
 * {@code offboarding/{tenantId}/} — hors de {@code tenants/{tenantId}/}, pour
 * qu'elle ne s'inclue pas elle-même et qu'on sache l'effacer à part.
 *
 * <p>Contenu, lisible sans QualitOS :
 * <ul>
 *   <li>la part d'api-core recopiée telle quelle ({@code db/api-core/},
 *       {@code db/iot-hub/}, {@code logo/}) ;</li>
 *   <li>{@code db/quality-engine/<table>.json} : un tableau JSON par table de
 *       l'empreinte du client, piste d'audit comprise ;</li>
 *   <li>{@code files/...} : chaque fichier déposé sous
 *       {@code tenants/{tenantId}/}, décompressé quand il a été stocké
 *       compressé (ADR 0094) ;</li>
 *   <li>{@code manifest.json} : chaque fichier avec son SHA-256 et sa taille ;</li>
 *   <li>{@code manifest.sig.json} : la signature hybride (Ed25519 + ML-DSA-65)
 *       de l'empreinte du manifeste, avec les clés publiques ;</li>
 *   <li>{@code LISEZMOI.txt} : comment vérifier.</li>
 * </ul>
 */
public class ZipTenantArchiveAdapter implements OffboardingPorts.TenantArchive {

    static final String FORMAT = "qualitos-tenant-export/1";
    static final String CONTENT_TYPE = "application/zip";
    private static final Pattern SATELLITE_ENTRY =
            Pattern.compile("(db/api-core|db/iot-hub|logo)/[A-Za-z0-9._-]+");
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);
    private static final int PAGE = 1000;

    private final DataSource dataSource;
    private final ObjectStorage storage;
    private final HybridSignatureService signer;
    private final ObjectMapper json;

    public ZipTenantArchiveAdapter(DataSource dataSource, ObjectStorage storage, HybridSignatureService signer,
                                   ObjectMapper json) {
        this.dataSource = dataSource;
        this.storage = storage;
        this.signer = signer;
        this.json = json;
    }

    static String archivePrefix(UUID tenantId) {
        return "offboarding/" + tenantId + "/";
    }

    static String filesPrefix(UUID tenantId) {
        return "tenants/" + tenantId + "/";
    }

    @Override
    public ExportReceipt build(UUID tenantId, Path satellitePart, Instant generatedAt) {
        if (storage == null) {
            throw new IllegalStateException("stockage objet non configuré : l'archive n'a nulle part où être déposée");
        }
        Path zip = null;
        try {
            zip = Files.createTempFile("qualitos-offboarding-", ".zip");
            List<ManifestEntry> manifest = new ArrayList<>();
            Map<String, Long> rows;
            try (ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(zip)))) {
                copySatellite(satellitePart, out, manifest);
                rows = exportDatabase(tenantId, out, manifest);
                exportFiles(tenantId, out, manifest);
                byte[] manifestBytes = manifestJson(tenantId, generatedAt, manifest, rows);
                String manifestSha = sha256(manifestBytes);
                put(out, "manifest.json", manifestBytes);
                put(out, "manifest.sig.json", signature(manifestSha));
                put(out, "LISEZMOI.txt", readme(tenantId, generatedAt).getBytes(StandardCharsets.UTF_8));
                out.finish();
                out.close();
                String key = archivePrefix(tenantId) + "export-" + STAMP.format(generatedAt) + ".zip";
                long size = Files.size(zip);
                String archiveSha = sha256(zip);
                storage.putFile(key, CONTENT_TYPE, zip);
                return new ExportReceipt(key, archiveSha, size, manifest.size(), manifestSha, rows);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("construction de l'archive interrompue", e);
        } finally {
            if (zip != null) {
                try {
                    Files.deleteIfExists(zip);
                } catch (IOException ignored) {
                    // Un fichier temporaire resté sur le volume du pod disparaît avec lui.
                }
            }
        }
    }

    // ------------------------------------------------------------ parts

    private void copySatellite(Path part, ZipOutputStream out, List<ManifestEntry> manifest) throws IOException {
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(part))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                if (!SATELLITE_ENTRY.matcher(entry.getName()).matches()) {
                    throw new IllegalArgumentException("entrée refusée dans la part d'export : " + entry.getName());
                }
                manifest.add(copy(out, entry.getName(), in));
            }
        }
    }

    private Map<String, Long> exportDatabase(UUID tenantId, ZipOutputStream out, List<ManifestEntry> manifest) {
        // Lecture sous le client désigné : la politique RLS n'y laisse voir que
        // ses lignes (et les lignes partagées), seconde barrière derrière les
        // conditions du plan.
        return TenantScope.callAs(tenantId, () -> {
            try (Connection c = dataSource.getConnection()) {
                c.setAutoCommit(false);
                c.setReadOnly(true);
                try {
                    return FootprintExporter.export(c, QualityEngineFootprint.plan(c), tenantId.toString(),
                            new FootprintExporter.TableSink() {
                                private HashingStream current;

                                @Override
                                public Writer begin(String table) throws IOException {
                                    out.putNextEntry(new ZipEntry("db/quality-engine/" + table + ".json"));
                                    current = new HashingStream(out);
                                    return new OutputStreamWriter(current, StandardCharsets.UTF_8);
                                }

                                @Override
                                public void end(String table, long count) throws IOException {
                                    out.closeEntry();
                                    manifest.add(current.entry("db/quality-engine/" + table + ".json"));
                                }
                            });
                } finally {
                    c.rollback();
                }
            } catch (SQLException e) {
                throw new IllegalStateException("lecture des données du client impossible : " + e.getMessage(), e);
            }
        });
    }

    private void exportFiles(UUID tenantId, ZipOutputStream out, List<ManifestEntry> manifest) throws IOException {
        String prefix = filesPrefix(tenantId);
        String after = null;
        while (true) {
            List<ObjectStorage.StoredObject> page = storage.list(prefix, after, PAGE);
            for (ObjectStorage.StoredObject o : page) {
                try (ObjectStorage.StoredContent content = storage.open(o.key());
                     InputStream body = "gzip".equalsIgnoreCase(content.contentEncoding())
                             ? new GZIPInputStream(content.body()) : content.body()) {
                    manifest.add(copy(out, "files/" + o.key().substring(prefix.length()), body));
                }
            }
            if (page.size() < PAGE) {
                return;
            }
            after = page.get(page.size() - 1).key();
        }
    }

    // ------------------------------------------------------------ manifeste

    private byte[] manifestJson(UUID tenantId, Instant generatedAt, List<ManifestEntry> entries,
                                Map<String, Long> rows) throws IOException {
        ObjectNode root = json.createObjectNode();
        root.put("format", FORMAT);
        root.put("tenantId", tenantId.toString());
        root.put("generatedAt", generatedAt.toString());
        root.put("hashAlgorithm", "SHA-256");
        ArrayNode files = root.putArray("files");
        for (ManifestEntry e : entries) {
            files.addObject().put("path", e.path()).put("sha256", e.sha256()).put("sizeBytes", e.size());
        }
        ObjectNode counts = root.putObject("qualityEngineRowCounts");
        rows.forEach(counts::put);
        return json.writerWithDefaultPrettyPrinter().writeValueAsBytes(root);
    }

    private byte[] signature(String manifestSha) throws IOException {
        SignatureEnvelope envelope = signer.sign(OffboardingService.MANIFEST_CONTEXT,
                manifestSha.getBytes(StandardCharsets.UTF_8));
        ObjectNode root = json.createObjectNode();
        root.put("signedFile", "manifest.json");
        root.put("manifestSha256", manifestSha);
        root.put("signedMessage", "le texte ASCII de manifestSha256 (64 caractères hexadécimaux minuscules)");
        root.put("suite", envelope.suiteName());
        root.put("keyRef", envelope.keyRef());
        root.put("signedAt", envelope.signedAt().toString());
        ArrayNode parts = root.putArray("signatures");
        Base64.Encoder b64 = Base64.getEncoder();
        for (SignatureEnvelope.Part p : envelope.parts()) {
            parts.addObject().put("algorithm", p.algorithm().name())
                    .put("publicKey", b64.encodeToString(p.publicKey()))
                    .put("signature", b64.encodeToString(p.signature()));
        }
        root.put("envelope", envelope.encode());
        return json.writerWithDefaultPrettyPrinter().writeValueAsBytes(root);
    }

    static String readme(UUID tenantId, Instant generatedAt) {
        return "Export des donnees du client " + tenantId + " (QualitOS), genere le " + generatedAt + ".\n\n"
                + "db/<service>/<table>.json : les lignes du client, une table par fichier, un objet JSON par ligne.\n"
                + "files/ : les fichiers deposes par le client, dans leur arborescence de stockage.\n"
                + "logo/ : le logo du client, s'il en a depose un.\n"
                + "manifest.json : chaque fichier de l'archive avec son empreinte SHA-256 et sa taille.\n"
                + "manifest.sig.json : la signature de l'empreinte SHA-256 de manifest.json.\n\n"
                + "Verifier : calculer le SHA-256 de manifest.json et le comparer a manifestSha256 ; verifier\n"
                + "chaque signature (Ed25519, ML-DSA-65) sur le texte de manifestSha256 avec la cle publique jointe ;\n"
                + "puis comparer le SHA-256 de chaque fichier a celui du manifeste.\n";
    }

    // ------------------------------------------------------------ outils

    private static ManifestEntry copy(ZipOutputStream out, String path, InputStream in) throws IOException {
        out.putNextEntry(new ZipEntry(path));
        HashingStream hashing = new HashingStream(out);
        in.transferTo(hashing);
        hashing.flush();
        out.closeEntry();
        return hashing.entry(path);
    }

    private static void put(ZipOutputStream out, String path, byte[] bytes) throws IOException {
        out.putNextEntry(new ZipEntry(path));
        out.write(bytes);
        out.closeEntry();
    }

    static String sha256(byte[] bytes) {
        return HexFormat.of().formatHex(digest().digest(bytes));
    }

    static String sha256(Path file) throws IOException {
        MessageDigest md = digest();
        try (InputStream in = new DigestInputStream(Files.newInputStream(file), md)) {
            in.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(md.digest());
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    /** Un fichier de l'archive, tel que le manifeste le décrit. */
    record ManifestEntry(String path, String sha256, long size) {
    }

    /** Écrit dans l'entrée en cours en calculant son empreinte ; ne ferme jamais l'archive. */
    static final class HashingStream extends FilterOutputStream {
        private final MessageDigest md = digest();
        private long size;

        HashingStream(OutputStream out) {
            super(out);
        }

        @Override
        public void write(int b) throws IOException {
            out.write(b);
            md.update((byte) b);
            size++;
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            md.update(b, off, len);
            size += len;
        }

        @Override
        public void close() throws IOException {
            flush();
        }

        ManifestEntry entry(String path) {
            return new ManifestEntry(path, HexFormat.of().formatHex(md.digest()), size);
        }
    }
}
