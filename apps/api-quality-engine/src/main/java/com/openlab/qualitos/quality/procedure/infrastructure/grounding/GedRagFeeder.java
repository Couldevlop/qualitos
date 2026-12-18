package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.docs.Document;
import com.openlab.qualitos.quality.docs.DocumentStatus;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.VersionStatus;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Verse au corpus RAG du client les versions publiées en vigueur de sa GED, EN
 * ARRIÈRE-PLAN : la rédaction d'une procédure n'attend ni l'extraction des fichiers
 * ni l'indexation, et ne tient aucune connexion à la base pendant ce temps.
 *
 * <p>Borné de bout en bout : un seul fil, une file de {@value #QUEUE} demandes (au-delà,
 * la demande est abandonnée, la suivante la reprendra), une seule alimentation en
 * cours par client, {@value GedRagGroundingAdapter#BATCH} versions par passage.
 *
 * <p>Chaque version est versée seule : un document qui échoue n'emporte pas le lot.
 * Un échec est inscrit avec son nombre de tentatives et sa prochaine échéance
 * ({@value #BACKOFF_MINUTES} min, doublée à chaque échec) ; après {@value #MAX_ATTEMPTS}
 * tentatives la version n'est plus proposée. Une panne ne fait donc plus réessayer
 * toute la GED à chaque rédaction.
 *
 * <p>Une version versée retire ensuite du corpus les fragments des versions antérieures
 * du même document : ils ne sont plus en vigueur. La purge fait partie du versement ;
 * si elle échoue, la version est inscrite en échec et reprise plus tard, ce que
 * l'identifiant déterministe des fragments rend sans doublon.
 *
 * <p>Le fil de fond n'hérite d'aucun contexte : le client est posé pour la durée de
 * la tâche (isolement RLS et en-tête de la passerelle), puis retiré.
 */
@Component
public class GedRagFeeder {

    static final int QUEUE = 64;
    static final int MAX_ATTEMPTS = 6;
    static final long BACKOFF_MINUTES = 15;
    /** Clé commune à toutes les versions d'un document GED, au corpus RAG. */
    static final String DOCUMENT_PREFIX = "ged-document-";

    private static final Logger log = LoggerFactory.getLogger(GedRagFeeder.class);

    private final AiGatewayClient ai;
    private final PublishedGedVersionQuery versions;
    private final ProcedureRagIngestionJpaRepository ingestions;
    private final GedTextExtractor extractor;
    private final Clock clock;
    private final ExecutorService executor;
    private final Set<UUID> inFlight = ConcurrentHashMap.newKeySet();

    @Autowired
    public GedRagFeeder(AiGatewayClient ai, PublishedGedVersionQuery versions,
                        ProcedureRagIngestionJpaRepository ingestions, GedTextExtractor extractor, Clock clock) {
        this(ai, versions, ingestions, extractor, clock, new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(QUEUE), r -> {
                    Thread t = new Thread(r, "procedure-ged-rag-feed");
                    t.setDaemon(true);
                    return t;
                }, new ThreadPoolExecutor.AbortPolicy()));
    }

    GedRagFeeder(AiGatewayClient ai, PublishedGedVersionQuery versions,
                 ProcedureRagIngestionJpaRepository ingestions, GedTextExtractor extractor, Clock clock,
                 ExecutorService executor) {
        this.ai = ai;
        this.versions = versions;
        this.ingestions = ingestions;
        this.extractor = extractor;
        this.clock = clock;
        this.executor = executor;
    }

    /** Demande une alimentation pour ce client ; rend la main tout de suite. */
    public void request(UUID tenant) {
        if (!inFlight.add(tenant)) {
            return;
        }
        try {
            executor.execute(() -> run(tenant));
        } catch (RejectedExecutionException e) {
            inFlight.remove(tenant);
            log.warn("Alimentation du corpus RAG différée : file pleine");
        }
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }

    void run(UUID tenant) {
        try {
            TenantContext.setTenantId(tenant.toString());
            feed(tenant);
        } catch (RuntimeException e) {
            log.warn("Alimentation du corpus RAG interrompue ({})", e.getClass().getSimpleName());
        } finally {
            TenantContext.clear();
            inFlight.remove(tenant);
        }
    }

    /** Un passage : les versions dues, une par une. */
    void feed(UUID tenant) {
        Instant now = clock.instant();
        List<DocumentVersion> due = versions.findDueForIngestion(tenant, VersionStatus.PUBLISHED,
                DocumentStatus.ACTIVE, now, MAX_ATTEMPTS, PageRequest.of(0, GedRagGroundingAdapter.BATCH));
        for (DocumentVersion v : due) {
            ingest(tenant, v, now);
        }
    }

    private void ingest(UUID tenant, DocumentVersion v, Instant now) {
        String text;
        try {
            text = extractor.text(v);
            if (!text.isBlank()) {
                ai.ragIngest(List.of(source(v, text)));
            }
            purgeEarlierVersions(v);
        } catch (RuntimeException e) {
            log.warn("Version GED non versée au corpus RAG ({})", e.getClass().getSimpleName());
            record(tenant, v.getId(), null, now, false);
            return;
        }
        record(tenant, v.getId(), sha256(text), now, true);
    }

    private void record(UUID tenant, UUID versionId, String sha, Instant now, boolean ingested) {
        try {
            ProcedureRagIngestionJpaEntity row = ingestions.findByTenantIdAndDocumentVersionId(tenant, versionId)
                    .orElseGet(() -> new ProcedureRagIngestionJpaEntity(UUID.randomUUID(), tenant, versionId));
            if (ingested) {
                row.ingested(sha, now);
            } else {
                row.failed(now, nextAttempt(row.getAttempts() + 1, now));
            }
            ingestions.save(row);
        } catch (RuntimeException e) {
            log.warn("Registre d'indexation RAG non mis à jour ({})", e.getClass().getSimpleName());
        }
    }

    /** {@value #BACKOFF_MINUTES} min après le premier échec, doublé à chaque nouvel échec. */
    static Instant nextAttempt(int attempts, Instant now) {
        int n = Math.max(1, Math.min(attempts, MAX_ATTEMPTS));
        return now.plus(Duration.ofMinutes(BACKOFF_MINUTES << (n - 1)));
    }

    /** Les fragments du même document qui ne sont pas ceux de cette version. */
    private void purgeEarlierVersions(DocumentVersion v) {
        Document d = v.getDocument();
        if (d == null || d.getId() == null) {
            return;
        }
        ai.ragPurge(DOCUMENT_PREFIX + d.getId(), GedRagGroundingAdapter.SOURCE_PREFIX + v.getId());
    }

    private static Map<String, Object> source(DocumentVersion v, String text) {
        Document d = v.getDocument();
        String title = d == null ? "" : d.getCode() + " — " + d.getTitle();
        Map<String, Object> source = new HashMap<>();
        source.put("source_id", GedRagGroundingAdapter.SOURCE_PREFIX + v.getId());
        source.put("title", title.length() > 500 ? title.substring(0, 500) : title);
        source.put("content", text);
        source.put("origin", GedRagGroundingAdapter.ORIGIN);
        source.put("licence", GedRagGroundingAdapter.LICENCE);
        source.put("version", String.valueOf(v.getVersionNumber()));
        source.put("url", "");
        if (d != null && d.getId() != null) {
            source.put("document", DOCUMENT_PREFIX + d.getId());
        }
        return source;
    }

    static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
