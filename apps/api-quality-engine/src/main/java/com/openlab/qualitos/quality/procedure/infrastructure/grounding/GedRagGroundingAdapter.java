package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.docs.Document;
import com.openlab.qualitos.quality.docs.DocumentStatus;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.VersionStatus;
import com.openlab.qualitos.quality.procedure.application.GedGroundingPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * La GED du client comme source de la rédaction (ADR 0046, 0049) : avant chaque
 * interrogation, les versions publiées en vigueur pas encore indexées sont versées à
 * son corpus RAG — par lots, une fois chacune —, puis le corpus est interrogé et
 * chaque passage est rendu avec le code et le titre de son document.
 *
 * <p>L'interrogation ne rapporte que des passages : aucune réponse n'est rédigée par
 * un modèle, l'invite de la rédaction est la seule à partir chez le fournisseur
 * (§18.2 #4). Elle en demande davantage qu'il n'en faut : les fragments d'une version
 * remplacée depuis restent au corpus et sont écartés ici, ils ne doivent pas évincer
 * les passages en vigueur.
 *
 * <p>Seules les versions publiées en vigueur entrent : ce sont celles que tout membre
 * du client peut lire (ADR 0081). Un passage d'une version remplacée depuis n'est plus
 * cité. Le client vient du contexte (le jeton), jamais d'un paramètre ; le corpus lui
 * appartient (collection par client côté ai-service).
 *
 * <p>Une panne de l'alimentation ou de l'interrogation rend une liste vide, journalisée
 * sans contenu : la GED enrichit la rédaction, elle ne la conditionne pas.
 */
@Component
public class GedRagGroundingAdapter implements GedGroundingPort {

    static final int BATCH = 50;
    static final int EXCERPT_MAX = 600;
    static final int QUERY_MAX = 2000;
    /** Passages demandés par passage rendu : de quoi remplacer ceux d'une version remplacée. */
    static final int FETCH_FACTOR = 3;
    /** Le plafond de l'ai-service pour une interrogation. */
    static final int FETCH_MAX = 20;
    static final String SOURCE_PREFIX = "ged-";
    static final String ORIGIN = "qualitos.documents";
    /** Licence « propre au client » (ADR 0046) : ses documents lui appartiennent. */
    static final String LICENCE = "tenant-owned";

    private static final Logger log = LoggerFactory.getLogger(GedRagGroundingAdapter.class);
    private static final Pattern CONTROLS = Pattern.compile("[\\p{Cc}\\p{Cf}]+");

    private final AiGatewayClient ai;
    private final PublishedGedVersionQuery versions;
    private final ProcedureRagIngestionJpaRepository ingestions;
    private final GedTextExtractor extractor;
    private final Clock clock;

    public GedRagGroundingAdapter(AiGatewayClient ai, PublishedGedVersionQuery versions,
                                  ProcedureRagIngestionJpaRepository ingestions, GedTextExtractor extractor,
                                  Clock clock) {
        this.ai = ai;
        this.versions = versions;
        this.ingestions = ingestions;
        this.extractor = extractor;
        this.clock = clock;
    }

    @Override
    public List<GroundingPassage> passages(String query, int limit) {
        if (!TenantContext.hasTenant() || query == null || query.isBlank()) {
            return List.of();
        }
        UUID tenant = UUID.fromString(TenantContext.getTenantId());
        int k = Math.max(1, Math.min(20, limit));
        feed(tenant);
        Map<String, Object> response;
        try {
            String q = query.trim();
            response = ai.ragRetrieve(q.length() > QUERY_MAX ? q.substring(0, QUERY_MAX) : q,
                    Math.min(FETCH_MAX, k * FETCH_FACTOR));
        } catch (RuntimeException e) {
            log.warn("Interrogation du corpus RAG indisponible ({})", e.getClass().getSimpleName());
            return List.of();
        }
        return toPassages(tenant, response, k);
    }

    /** Verse au corpus les versions publiées pas encore indexées, par lot borné. */
    void feed(UUID tenant) {
        List<DocumentVersion> pending;
        try {
            pending = versions.findPublishedNotIngested(tenant, VersionStatus.PUBLISHED, DocumentStatus.ACTIVE,
                    PageRequest.of(0, BATCH));
        } catch (RuntimeException e) {
            log.warn("Lecture des versions GED \u00e0 indexer impossible ({})", e.getClass().getSimpleName());
            return;
        }
        if (pending.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        List<Map<String, Object>> sources = new ArrayList<>();
        List<ProcedureRagIngestionJpaEntity> done = new ArrayList<>();
        for (DocumentVersion v : pending) {
            String text = extractor.text(v);
            done.add(new ProcedureRagIngestionJpaEntity(UUID.randomUUID(), tenant, v.getId(), sha256(text), now));
            if (text.isBlank()) {
                continue;
            }
            Document d = v.getDocument();
            String title = (d == null ? "" : d.getCode() + " \u2014 " + d.getTitle());
            Map<String, Object> source = new HashMap<>();
            source.put("source_id", SOURCE_PREFIX + v.getId());
            source.put("title", title.length() > 500 ? title.substring(0, 500) : title);
            source.put("content", text);
            source.put("origin", ORIGIN);
            source.put("licence", LICENCE);
            source.put("version", String.valueOf(v.getVersionNumber()));
            source.put("url", "");
            sources.add(source);
        }
        try {
            if (!sources.isEmpty()) {
                ai.ragIngest(sources);
            }
            ingestions.recordAll(done);
        } catch (RuntimeException e) {
            log.warn("Alimentation du corpus RAG interrompue ({})", e.getClass().getSimpleName());
        }
    }

    private List<GroundingPassage> toPassages(UUID tenant, Map<String, Object> response, int limit) {
        Object raw = response == null ? null : response.get("documents");
        if (!(raw instanceof List<?> docs)) {
            return List.of();
        }
        Map<UUID, Map<?, ?>> best = new LinkedHashMap<>();
        for (Object o : docs) {
            if (!(o instanceof Map<?, ?> m)) {
                continue;
            }
            UUID id = versionId(m.get("document_id"));
            if (id == null) {
                continue;
            }
            Map<?, ?> previous = best.get(id);
            if (previous == null || score(m) > score(previous)) {
                best.put(id, m);
            }
        }
        if (best.isEmpty()) {
            return List.of();
        }
        Map<UUID, PublishedGedVersionQuery.PublishedVersionLabel> labels = new HashMap<>();
        try {
            for (PublishedGedVersionQuery.PublishedVersionLabel l : versions.findPublishedLabels(tenant,
                    best.keySet(), VersionStatus.PUBLISHED, DocumentStatus.ACTIVE)) {
                labels.put(l.getVersionId(), l);
            }
        } catch (RuntimeException e) {
            log.warn("Lecture des documents cit\u00e9s impossible ({})", e.getClass().getSimpleName());
            return List.of();
        }
        List<GroundingPassage> out = new ArrayList<>();
        for (Map.Entry<UUID, Map<?, ?>> e : best.entrySet()) {
            PublishedGedVersionQuery.PublishedVersionLabel label = labels.get(e.getKey());
            if (label == null || out.size() >= limit) {
                continue;
            }
            out.add(new GroundingPassage(label.getCode(), label.getTitle(), excerpt(e.getValue().get("excerpt")),
                    score(e.getValue())));
        }
        return List.copyOf(out);
    }

    /** {@code ged-<version>#<fragment>} vers la version ; tout autre identifiant n'est pas de la GED. */
    static UUID versionId(Object documentId) {
        if (documentId == null) {
            return null;
        }
        String s = String.valueOf(documentId);
        if (!s.startsWith(SOURCE_PREFIX)) {
            return null;
        }
        int hash = s.indexOf('#');
        String id = s.substring(SOURCE_PREFIX.length(), hash < 0 ? s.length() : hash);
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static double score(Map<?, ?> m) {
        return m.get("score") instanceof Number n ? n.doubleValue() : 0;
    }

    static String excerpt(Object value) {
        String s = value == null ? "" : CONTROLS.matcher(String.valueOf(value)).replaceAll(" ").trim();
        return s.length() > EXCERPT_MAX ? s.substring(0, EXCERPT_MAX) : s;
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
