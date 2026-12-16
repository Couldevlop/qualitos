package com.openlab.qualitos.core.offboarding.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;
import com.openlab.qualitos.core.offboarding.application.RemoteServiceException;
import com.openlab.qualitos.core.offboarding.domain.ArchiveFacts;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.StreamingHttpOutputMessage;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Appelle la surface {@code /api/v1/platform/offboarding/{tenantId}} du moteur
 * qualité avec le jeton de l'éditeur. Un refus du moteur (second facteur
 * absent, état) remonte tel quel ; aucun repli silencieux.
 */
public class QualityEngineOffboardingAdapter implements OffboardingPorts.QualityEngine {

    static final String PROPERTY = "qualitos.quality-engine.base-url";
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper();

    private final String baseUrl;
    private final RestClient client;

    public QualityEngineOffboardingAdapter(String baseUrl, RestClient client) {
        this.baseUrl = baseUrl;
        this.client = client;
    }

    private String uri(UUID tenantId, String path) {
        return BearerToken.requireBaseUrl(baseUrl, PROPERTY) + "/api/v1/platform/offboarding/" + tenantId + path;
    }

    @Override
    public OffboardingPorts.ExportJob startExport(UUID tenantId, OffboardingPorts.PartWriter satellitePart) {
        String bearer = BearerToken.current();
        JsonNode job = call(() -> client.post().uri(uri(tenantId, "/export"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                .contentType(MediaType.parseMediaType("application/zip"))
                .body((StreamingHttpOutputMessage.Body) satellitePart::writeTo)
                .retrieve().body(String.class), "le lancement de l'export");
        return exportJob(job);
    }

    @Override
    public Optional<OffboardingPorts.ExportJob> exportJob(UUID tenantId) {
        return get(uri(tenantId, "/export")).map(QualityEngineOffboardingAdapter::exportJob);
    }

    @Override
    public OffboardingPorts.DownloadLink exportLink(UUID tenantId) {
        String bearer = BearerToken.current();
        JsonNode link = call(() -> client.get().uri(uri(tenantId, "/export/link"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                .retrieve().body(String.class), "le lien de téléchargement");
        return new OffboardingPorts.DownloadLink(link.path("url").asText(), Instant.parse(link.path("expiresAt").asText()));
    }

    @Override
    public OffboardingPorts.PurgeJob startPurge(UUID tenantId) {
        String bearer = BearerToken.current();
        JsonNode job = call(() -> client.post().uri(uri(tenantId, "/purge"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                .retrieve().body(String.class), "le lancement de l'effacement");
        return purgeJob(job);
    }

    @Override
    public Optional<OffboardingPorts.PurgeJob> purgeJob(UUID tenantId) {
        return get(uri(tenantId, "/purge")).map(QualityEngineOffboardingAdapter::purgeJob);
    }

    @Override
    public OffboardingPorts.Seal seal(UUID tenantId, String sha256Hex) {
        String bearer = BearerToken.current();
        JsonNode seal = call(() -> client.post().uri(uri(tenantId, "/certificate-seal"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("sha256", sha256Hex))
                .retrieve().body(String.class), "le scellement du certificat");
        return new OffboardingPorts.Seal(seal.path("signatureEnvelope").asText(), seal.path("anchorRef").asText());
    }

    private Optional<JsonNode> get(String uri) {
        String bearer = BearerToken.current();
        try {
            return Optional.ofNullable(client.get().uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                    .retrieve().body(String.class)).filter(b -> !b.isBlank())
                    .map(QualityEngineOffboardingAdapter::parse);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw remote("la lecture de l'état", e);
        }
    }

    private static JsonNode call(java.util.function.Supplier<String> request, String what) {
        String body;
        try {
            body = request.get();
        } catch (RestClientException e) {
            throw remote(what, e);
        }
        if (body == null || body.isBlank()) {
            throw new RemoteServiceException("le moteur qualité n'a rien répondu pour " + what);
        }
        return parse(body);
    }

    /**
     * Le corps est lu en texte puis analysé ici : la réponse ne dépend pas du
     * convertisseur JSON que porte le {@link RestClient} reçu.
     */
    static JsonNode parse(String body) {
        try {
            return JSON.readTree(body);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new RemoteServiceException("réponse illisible : " + e.getOriginalMessage(), e);
        }
    }

    static RuntimeException remote(String what, RestClientException e) {
        if (e instanceof RestClientResponseException r && r.getStatusCode().isSameCodeAs(HttpStatus.FORBIDDEN)
                && r.getResponseBodyAsString().contains("step-up-required")) {
            return new com.openlab.qualitos.core.offboarding.application.SecondFactorRequiredException();
        }
        return new RemoteServiceException("le moteur qualité a refusé " + what + " : " + e.getMessage(), e);
    }

    static OffboardingPorts.JobStatus status(JsonNode job) {
        return OffboardingPorts.JobStatus.valueOf(job.path("status").asText());
    }

    static Instant instant(JsonNode node) {
        return node == null || node.isNull() || node.isMissingNode() ? null : Instant.parse(node.asText());
    }

    static OffboardingPorts.ExportJob exportJob(JsonNode job) {
        JsonNode e = job.path("export");
        ArchiveFacts facts = e.isObject()
                ? new ArchiveFacts(e.path("archiveSha256").asText(), e.path("sizeBytes").asLong(),
                e.path("fileCount").asInt(), e.path("manifestSha256").asText())
                : null;
        return new OffboardingPorts.ExportJob(status(job), instant(job.get("finishedAt")),
                job.path("failureReason").isNull() ? null : job.path("failureReason").asText(null), facts);
    }

    static OffboardingPorts.PurgeJob purgeJob(JsonNode job) {
        JsonNode p = job.path("purge");
        Map<String, Long> counts = new LinkedHashMap<>();
        p.path("deletedRows").fields().forEachRemaining(f -> counts.put(f.getKey(), f.getValue().asLong()));
        JsonNode trail = p.path("auditTrail");
        if (trail.isObject()) {
            counts.put("audit_events (piste d'audit)", trail.path("events").asLong());
            counts.put("audit_event_counters (piste d'audit)", trail.path("counters").asLong());
            counts.put("anchor_receipts (piste d'audit)", trail.path("anchorReceipts").asLong());
        }
        if (p.has("filesDeleted") && !p.path("filesDeleted").isNull()) {
            counts.put("fichiers du stockage objet", p.path("filesDeleted").asLong());
        }
        if (p.has("archivesDeleted") && !p.path("archivesDeleted").isNull()) {
            counts.put("archives d'export", p.path("archivesDeleted").asLong());
        }
        String rag = p.path("ragCollection").isTextual() ? p.path("ragCollection").asText() : null;
        return new OffboardingPorts.PurgeJob(status(job), instant(job.get("finishedAt")),
                job.path("failureReason").isNull() ? null : job.path("failureReason").asText(null), counts, rag);
    }
}
