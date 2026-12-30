package com.openlab.qualitos.quality.aigateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.ai.guard.AiCallContext;
import com.openlab.qualitos.quality.ai.guard.AiGuard;
import com.openlab.qualitos.quality.airouting.application.AiKeyVaultUnavailableException;
import com.openlab.qualitos.quality.airouting.application.AiProviderKeyResolver;
import com.openlab.qualitos.quality.airouting.application.TenantAiPolicyResolver;
import com.openlab.qualitos.quality.airouting.domain.AiProvider;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Client serveur-à-serveur vers la passerelle IA {@code ai-service} (CLAUDE.md §12.2,
 * §18.2 règle 4 : tout appel LLM passe par la passerelle, qui applique redaction PII +
 * bouclier anti-injection). Le SPA appelle api-quality-engine (JWT utilisateur validé) ;
 * api-quality-engine relaie vers ai-service.
 *
 * <p>Auth (cf. ADR 0014) : en dev, en-tête {@code X-Dev-Claims} (ai-service avec
 * {@code QOS_DEV_AUTH=1}) — le tenant provient du {@link TenantContext} (JWT, jamais du body).
 * En prod : jeton OIDC client_credentials d'audience {@code qualitos-ai}, accompagné de
 * l'en-tête {@code X-Tenant-Id} (ADR 0048) — un tel jeton représente une machine et ne porte
 * aucun tenant ; l'ai-service ne croit cet en-tête que d'un {@code azp} de confiance.
 *
 * <p>Souveraineté (ADR 0102) : chaque appel <em>LLM</em> porte le fournisseur auquel le
 * tenant est épinglé. Un tenant sur {@code ollama} ne voit donc jamais ses prompts
 * partir vers un tiers, et l'ai-service ne bascule pas d'un fournisseur à l'autre.
 *
 * <p>Clés de fournisseur (ADR 0169) : le même appel porte, en en-tête et jamais dans
 * le corps, la clé effective du tenant pour chaque fournisseur externe qui pourrait
 * le servir — la sienne, sinon celle de la plateforme saisie en console. Chaque clé
 * voyage sous le nom de SON fournisseur ; l'ai-service ne les croit que du client de
 * service, et retombe sur son environnement quand aucune n'est jointe.
 */
@Component
public class AiGatewayClient {

    /** Sujet de service (déterministe) porté dans X-Dev-Claims pour l'appel interne. */
    private static final UUID SERVICE_SUBJECT = UUID.fromString("0000000a-0000-0000-0000-000000000a01");

    /**
     * Mode d'authentification des appels engine → ai-service.
     *
     * <p>{@code dev-claims} n'a de sens qu'en développement : l'en-tête déclare le tenant
     * et les rôles sans preuve, et l'ai-service ne l'accepte que si {@code QOS_DEV_AUTH}
     * est actif. {@code bearer} est le mode attendu partout ailleurs.
     */
    private enum AuthMode { DEV_CLAIMS, BEARER }

    private final RestClient client;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AiGuard guard;
    private final AuthMode authMode;
    private final AiServiceTokenProvider tokenProvider;
    private final TenantAiPolicyResolver providerResolver;
    private final AiProviderKeyResolver keyResolver;

    public AiGatewayClient(
            @Value("${qualitos.ai.base-url:http://localhost:8085}") String baseUrl,
            @Value("${qualitos.ai.connect-timeout-ms:5000}") int connectTimeoutMs,
            @Value("${qualitos.ai.read-timeout-ms:260000}") int readTimeoutMs,
            @Value("${qualitos.ai.auth:dev-claims}") String authMode,
            AiGuard guard,
            AiServiceTokenProvider tokenProvider,
            TenantAiPolicyResolver providerResolver,
            AiProviderKeyResolver keyResolver) {
        this.guard = guard;
        this.tokenProvider = tokenProvider;
        this.providerResolver = providerResolver;
        this.keyResolver = keyResolver;
        String raw = authMode == null ? "" : authMode.trim().toLowerCase();
        this.authMode = switch (raw) {
            case "", "dev-claims" -> AuthMode.DEV_CLAIMS;
            case "bearer" -> AuthMode.BEARER;
            // Un mode inconnu ne doit pas se dégrader silencieusement vers dev-claims :
            // ce serait exactement la faille que ce mode est censé fermer.
            default -> throw new IllegalArgumentException(
                    "qualitos.ai.auth invalide : '" + raw + "' (attendu : dev-claims | bearer)");
        };
        // Timeouts CONFIGURABLES (cf. ADR 0014). Le read-timeout doit rester
        // > OLLAMA_TIMEOUT_S côté ai-service (lui-même > latence du modèle). Pour un
        // modèle plus lent/précis sur CPU (ex. qualitos-sql-lite), relever de concert
        // qualitos.ai.read-timeout-ms ET OLLAMA_TIMEOUT_S — sans toucher au code.
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(connectTimeoutMs);
        rf.setReadTimeout(readTimeoutMs);
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(rf).build();
    }

    public AiCompletionResult complete(String systemPrompt, String userPrompt, int maxTokens) {
        return complete(systemPrompt, userPrompt, maxTokens, null);
    }

    /**
     * Comme {@link #complete(String, String, int)}, en demandant une sortie structurée :
     * {@code "json"} ou un schéma JSON, transmis à ai-service dans {@code response_format}.
     * Un fournisseur qui ne sait pas contraindre sa sortie l'ignore : l'appelant valide
     * toujours la réponse. {@code null} : aucune contrainte, comme la forme à trois arguments.
     */
    public AiCompletionResult complete(String systemPrompt, String userPrompt, int maxTokens,
                                       Object responseFormat) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        Map<String, Object> body = new HashMap<>();
        body.put("system_prompt", systemPrompt);
        body.put("user_prompt", userPrompt);
        body.put("max_tokens", maxTokens);
        body.put("temperature", 0.2);
        if (responseFormat != null) {
            body.put("response_format", responseFormat);
        }
        auth = auth.andThen(routeToTenantProvider(body));
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "complete",
                (systemPrompt == null ? 0 : systemPrompt.length())
                        + (userPrompt == null ? 0 : userPrompt.length()));
        return postCompletion(body, auth, ctx);
    }

    /**
     * Fait lire une image par le modèle LOCAL, et par lui seul : une photo ne passe pas
     * par le caviardage, qui ne lit que du texte. Un client épinglé sur un fournisseur
     * externe est refusé, sans repli : sa politique (ADR 0102) n'est ni contournée ni
     * remplacée. Sans politique, le modèle local est imposé, quel que soit le défaut de
     * la plateforme.
     */
    public AiCompletionResult describeImage(String systemPrompt, String userPrompt, int maxTokens,
                                            Object responseFormat, byte[] image) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        UUID tenantId = UUID.fromString(TenantContext.getTenantId());
        Optional<AiProvider> pinned = providerResolver.providerFor(tenantId);
        if (pinned.isPresent() && pinned.get() != AiProvider.OLLAMA) {
            throw new AiExternalImageException(pinned.get().wireName());
        }
        Map<String, Object> body = new HashMap<>();
        body.put("system_prompt", systemPrompt);
        body.put("user_prompt", userPrompt);
        body.put("max_tokens", maxTokens);
        body.put("temperature", 0.0);
        body.put("response_format", responseFormat);
        body.put("provider", AiProvider.OLLAMA.wireName());
        body.put("image_base64", Base64.getEncoder().encodeToString(image));
        try {
            return postCompletion(body, authHeaders(tenantId), new AiCallContext(tenantId.toString(),
                    "describe-image", systemPrompt.length() + userPrompt.length()));
        } catch (AiRequestRejectedException refused) {
            if (refused.getCause() instanceof HttpClientErrorException.UnsupportedMediaType) {
                throw new AiImageUnsupportedException(refused);
            }
            throw refused;
        }
    }

    @SuppressWarnings("unchecked")
    private AiCompletionResult postCompletion(Map<String, Object> body, Consumer<HttpHeaders> auth,
                                              AiCallContext ctx) {
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/complete")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null || resp.get("text") == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA");
            }
            guard.recordSuccess(ctx.tenantId());
            return new AiCompletionResult(
                    String.valueOf(resp.get("text")),
                    String.valueOf(resp.getOrDefault("provider", "")),
                    intValue(resp.get("tokens_used")),
                    intValue(resp.get("latency_ms")));
        } catch (RestClientException e) {
            if (e instanceof HttpClientErrorException http) {
                // La passerelle a répondu : elle refuse la requête (texte trop long,
                // invite suspectée d'injection, champ hors bornes). Ce n'est pas une
                // panne, le disjoncteur n'a pas à la compter — sinon un utilisateur
                // ferme tout le chemin IA de son organisation en répétant un refus.
                guard.recordSuccess(ctx.tenantId());
                throw new AiRequestRejectedException(
                        "Requête refusée par la passerelle IA (" + http.getStatusCode().value() + ")", e);
            }
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible : " + e.getMessage(), e);
        }
    }

    /**
     * Relaie une requête NLQ (langage naturel → SQL validé → exécution read-only) vers
     * {@code ai-service} (§7.3). Renvoie la réponse JSON brute (mappée par la couche
     * application). Le tenant provient du {@link TenantContext} (JWT), jamais du body.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> askNlq(String question, int maxRows) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        Map<String, Object> body = new HashMap<>();
        body.put("question", question);
        body.put("max_rows", maxRows);
        // Le texte-vers-SQL est produit par un LLM : la question, et le schéma des
        // données du tenant, suivent sa politique comme tout autre prompt.
        auth = auth.andThen(routeToTenantProvider(body));
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "nlq",
                question == null ? 0 : question.length());
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/nlq/ask")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (NLQ)");
            }
            guard.recordSuccess(ctx.tenantId());
            return resp;
        } catch (RestClientException e) {
            if (e instanceof HttpClientErrorException http && http.getStatusCode().value() == 422) {
                // La passerelle a répondu : la question n'est pas traduisible en requête
                // sûre. Ce n'est pas une panne, le disjoncteur n'a pas à la compter.
                guard.recordSuccess(ctx.tenantId());
                throw new NlqUntranslatableException("Question non traduisible en requête sûre", e);
            }
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible (NLQ) : " + e.getMessage(), e);
        }
    }

    /**
     * Relaie une série de mesures vers la détection d'anomalies SPC de {@code ai-service}
     * (§3.4, §12.1 : limites de contrôle + 8 règles de Nelson, NumPy). Renvoie la réponse
     * JSON brute (mappée par la couche application). Le tenant provient du {@link TenantContext}
     * (JWT), jamais du body. {@code center}/{@code sigma} optionnels (baseline connue).
     *
     * <p>Bien que l'analyse SPC soit statistique (pas un LLM), elle passe par le même
     * garde-fou ({@link AiGuard}) que les appels IA : cloisonnement du débit/quota par
     * tenant sur la passerelle (OWASP LLM04, cohérence des chemins sortants).
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> detectSpc(List<Double> values, Double center, Double sigma) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        // Map.of refuse les valeurs null → construire la map en tenant compte de la baseline.
        Map<String, Object> body = new HashMap<>();
        body.put("values", values);
        if (center != null) {
            body.put("center", center);
        }
        if (sigma != null) {
            body.put("sigma", sigma);
        }
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "spc",
                values == null ? 0 : values.size());
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/spc/analyze")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (SPC)");
            }
            guard.recordSuccess(ctx.tenantId());
            return resp;
        } catch (RestClientException e) {
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible (SPC) : " + e.getMessage(), e);
        }
    }

    /**
     * Classe des textes d'exigences par proximité avec un document (ADR 0181), par
     * embeddings calculés localement : aucun modèle de langage n'est sollicité, donc aucun
     * fournisseur n'est à choisir. Même garde-fou de débit que les autres appels.
     *
     * @param requirements le texte de chaque exigence, sous une clé opaque
     * @return les clés, de la plus proche à la plus éloignée
     */
    public List<String> rankRequirements(String document, Map<String, String> requirements, int limit) {
        Map<String, Object> body = Map.of("document", document, "limit", limit,
                "requirements", keyedTexts(requirements));
        return compareRequirements("rank-requirements", body, document.length() + lengthOf(requirements),
                RankedRequirements.class, RankedRequirements::ranked)
                .stream().map(RankedRequirement::key).toList();
    }

    /**
     * L'exigence de chaque autre norme dont celle-ci est la plus proche, et réciproquement (ADR 0183).
     *
     * @param requirements toutes les exigences de la norme de départ, dont {@code key}
     * @param others       les exigences des normes à comparer, par norme
     * @return la clé de l'exigence voisine, par norme ; une norme sans voisine réciproque est absente
     */
    public Map<String, String> matchRequirement(String key, Map<String, String> requirements,
                                                Map<String, Map<String, String>> others) {
        Map<String, Object> body = Map.of("key", key, "requirements", keyedTexts(requirements),
                "others", others.entrySet().stream()
                        .map(e -> Map.of("key", e.getKey(), "requirements", keyedTexts(e.getValue()))).toList());
        int size = lengthOf(requirements)
                + others.values().stream().mapToInt(AiGatewayClient::lengthOf).sum();
        Map<String, String> matches = new LinkedHashMap<>();
        compareRequirements("match-requirement", body, size, MatchedRequirements.class, MatchedRequirements::matches)
                .forEach(m -> matches.put(m.standard(), m.requirement()));
        return matches;
    }

    private static List<Map<String, String>> keyedTexts(Map<String, String> texts) {
        return texts.entrySet().stream().map(e -> Map.of("key", e.getKey(), "text", e.getValue())).toList();
    }

    private static int lengthOf(Map<String, String> texts) {
        return texts.values().stream().mapToInt(String::length).sum();
    }

    private <T, I> List<I> compareRequirements(String operation, Map<String, Object> body, int size,
                                               Class<T> type, Function<T, List<I>> content) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), operation, size);
        guard.check(ctx);
        try {
            T resp = client.post()
                    .uri("/v1/ai/standards/{operation}", operation)
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(type);
            if (resp == null || content.apply(resp) == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (exigences)");
            }
            guard.recordSuccess(ctx.tenantId());
            return content.apply(resp);
        } catch (HttpClientErrorException refused) {
            // Un refus de cette requête n'est pas une panne : le disjoncteur ne la compte pas.
            guard.recordSuccess(ctx.tenantId());
            throw new AiRequestRejectedException(
                    "Requête refusée par la passerelle IA (" + refused.getStatusCode().value() + ")", refused);
        } catch (RestClientException e) {
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible (exigences) : " + e.getMessage(), e);
        }
    }

    record MatchedRequirement(String standard, String requirement) {
    }

    record MatchedRequirements(List<MatchedRequirement> matches) {
    }

    record RankedRequirement(String key, double score) {
    }

    record RankedRequirements(List<RankedRequirement> ranked) {
    }

    /**
     * Relaie une série de mesures vers la PRÉVISION de sortie des limites SPC
     * (§6.5 : « le processus Y va sortir des limites dans N périodes »).
     *
     * <p>La carte de contrôle dit si le procédé EST hors contrôle ; cet appel-ci dit
     * quand il VA l'être, ce qui est la seule des deux réponses sur laquelle un
     * opérateur peut encore agir. Même garde-fou, même cloisonnement de débit par
     * client que la détection : l'op est nommée {@code spc-forecast} pour que les
     * deux chemins se comptent séparément dans les quotas.
     *
     * @param horizon   nombre de périodes à projeter (1..60) ; défaut serveur si null
     * @param center    centre du procédé connu — avec {@code sigma} ou pas du tout
     * @param sigma     σ du procédé connu (> 0)
     * @param threshold risque à partir duquel une période est annoncée (0, 1]
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> forecastSpc(List<Double> values, Integer horizon,
                                           Double center, Double sigma, Double threshold) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        Map<String, Object> body = new HashMap<>();
        body.put("values", values);
        if (horizon != null) {
            body.put("horizon", horizon);
        }
        if (center != null) {
            body.put("center", center);
        }
        if (sigma != null) {
            body.put("sigma", sigma);
        }
        if (threshold != null) {
            body.put("threshold", threshold);
        }
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "spc-forecast",
                values == null ? 0 : values.size());
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/spc/forecast")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (prévision SPC)");
            }
            guard.recordSuccess(ctx.tenantId());
            return resp;
        } catch (RestClientException e) {
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException(
                    "Passerelle IA indisponible (prévision SPC) : " + e.getMessage(), e);
        }
    }

    /**
     * Relaie une matrice multivariée vers la détection d'anomalies non-supervisée de
     * {@code ai-service} (§3.4, §12.1 : Isolation Forest ou reconstruction par ACP,
     * NumPy). Renvoie la réponse JSON brute (mappée par la couche application). Le tenant
     * provient du {@link TenantContext} (JWT), jamais du body.
     *
     * <p>Comme pour le SPC, l'analyse est statistique (pas un LLM) mais passe par le même
     * garde-fou ({@link AiGuard}, op « anomaly ») : cloisonnement débit/quota par tenant
     * sur la passerelle (OWASP LLM04, cohérence des chemins sortants).
     *
     * @param samples       matrice échantillons × features
     * @param method        {@code isolation_forest} ou {@code reconstruction}
     * @param contamination fraction d'anomalies attendue (0, 0.5]
     * @param threshold     seuil explicite sur le score (optionnel ; sinon quantile)
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> detectAnomaly(
            List<List<Double>> samples, String method, Double contamination, Double threshold) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        // Map.of refuse les valeurs null → construire la map en tenant compte des optionnels.
        Map<String, Object> body = new HashMap<>();
        body.put("samples", samples);
        if (method != null) {
            body.put("method", method);
        }
        if (contamination != null) {
            body.put("contamination", contamination);
        }
        if (threshold != null) {
            body.put("threshold", threshold);
        }
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "anomaly",
                samples == null ? 0 : samples.size());
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/anomaly/detect")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (anomaly)");
            }
            guard.recordSuccess(ctx.tenantId());
            return resp;
        } catch (RestClientException e) {
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible (anomaly) : " + e.getMessage(), e);
        }
    }

    /**
     * Relaie une série de mesures KPI vers la prévision de {@code ai-service} (§6.5, §12.1 :
     * lissage exponentiel Holt-Winters, NumPy). Renvoie la réponse JSON brute (mappée par la
     * couche application). Le tenant provient du {@link TenantContext} (JWT), jamais du body.
     *
     * <p>Comme pour le SPC/anomaly, le calcul est statistique (pas un LLM) mais passe par le
     * même garde-fou ({@link AiGuard}, op « forecast ») : cloisonnement débit/quota par tenant
     * (OWASP LLM04, cohérence des chemins sortants).
     *
     * @param values         série chronologique (≥ 4 points)
     * @param target         valeur cible à atteindre
     * @param horizon        nombre de périodes à projeter (1..60)
     * @param direction      {@code at_least} ou {@code at_most}
     * @param seasonalPeriod période saisonnière (optionnelle ; null = pas de saisonnalité)
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> forecastKpi(
            List<Double> values, Double target, Integer horizon, String direction,
            Integer seasonalPeriod) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        // Map.of refuse les valeurs null → construire la map en tenant compte des optionnels.
        Map<String, Object> body = new HashMap<>();
        body.put("values", values);
        body.put("target", target);
        if (horizon != null) {
            body.put("horizon", horizon);
        }
        if (direction != null) {
            body.put("direction", direction);
        }
        if (seasonalPeriod != null) {
            body.put("seasonal_period", seasonalPeriod);
        }
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "forecast",
                values == null ? 0 : values.size());
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/predict/kpi")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (forecast)");
            }
            guard.recordSuccess(ctx.tenantId());
            return resp;
        } catch (RestClientException e) {
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible (forecast) : " + e.getMessage(), e);
        }
    }

    /**
     * Relaie une demande d'explication d'anomalie vers {@code ai-service} (§12.3 :
     * Kernel SHAP attribuant le score d'Isolation Forest aux features, NumPy). Renvoie la
     * réponse JSON brute (mappée par la couche application). Tenant via {@link TenantContext}
     * (JWT), jamais du body. Même garde-fou ({@link AiGuard}, op « anomaly-explain »).
     *
     * @param samples matrice échantillons × features
     * @param index   index (0-based) de l'échantillon à expliquer
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> explainAnomaly(List<List<Double>> samples, Integer index) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        Map<String, Object> body = new HashMap<>();
        body.put("samples", samples);
        body.put("index", index);
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "anomaly-explain",
                samples == null ? 0 : samples.size());
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/anomaly/explain")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (anomaly-explain)");
            }
            guard.recordSuccess(ctx.tenantId());
            return resp;
        } catch (RestClientException e) {
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible (anomaly-explain) : " + e.getMessage(), e);
        }
    }

    /**
     * Relaie une liste de textes de non-conformités vers le clustering de {@code ai-service}
     * (§4.3, §12.1 : TF-IDF + DBSCAN densité, NumPy). Renvoie la réponse JSON brute (mappée
     * par la couche application). Le tenant provient du {@link TenantContext} (JWT), jamais du
     * body. Même garde-fou ({@link AiGuard}, op « nccluster ») que les autres chemins IA.
     *
     * @param texts      textes de NC (≥ 2)
     * @param threshold  similarité cosinus minimale du voisinage (optionnel)
     * @param minSamples taille minimale du voisinage d'un point-cœur (optionnel)
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> clusterNc(List<String> texts, Double threshold, Integer minSamples) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        Map<String, Object> body = new HashMap<>();
        body.put("texts", texts);
        if (threshold != null) {
            body.put("threshold", threshold);
        }
        if (minSamples != null) {
            body.put("min_samples", minSamples);
        }
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "nccluster",
                texts == null ? 0 : texts.size());
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/predict/nc-clusters")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (nccluster)");
            }
            guard.recordSuccess(ctx.tenantId());
            return resp;
        } catch (RestClientException e) {
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible (nccluster) : " + e.getMessage(), e);
        }
    }

    /**
     * Relaie un lot de réclamations vers l'analyse NLP de {@code ai-service} (§4.9, §12.1 :
     * sentiment lexical + classification + criticité). Renvoie la réponse JSON brute (mappée
     * par la couche application). Tenant via {@link TenantContext} (JWT), jamais du body. Même
     * garde-fou ({@link AiGuard}, op « complaint-nlp »).
     *
     * @param texts      réclamations à analyser
     * @param categories taxonomie optionnelle {catégorie: [termes-graines]} (null = défaut)
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> analyzeComplaints(
            List<String> texts, Map<String, List<String>> categories) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        Map<String, Object> body = new HashMap<>();
        body.put("texts", texts);
        if (categories != null) {
            body.put("categories", categories);
        }
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "complaint-nlp",
                texts == null ? 0 : texts.size());
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/complaints/analyze")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (complaint-nlp)");
            }
            guard.recordSuccess(ctx.tenantId());
            return resp;
        } catch (RestClientException e) {
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible (complaint-nlp) : " + e.getMessage(), e);
        }
    }

    /**
     * Relaie une demande d'audit blanc vers {@code ai-service} (Standards Hub §8.4
     * onglet 7) : l'IA génère 30-100 questions ciblées sur les clauses à risque et
     * confronte chaque clause aux preuves disponibles (gap analysis). Renvoie la
     * réponse JSON brute (mappée par la couche application). Le tenant provient du
     * {@link TenantContext} (JWT), jamais du body (§18.2 #2/#4). Même garde-fou
     * ({@link AiGuard}, op « mock-audit ») que les autres chemins IA.
     *
     * @param body corps de requête pré-construit (norme + clauses à risque) ; le
     *             nombre de clauses sert d'unité de débit pour le garde-fou
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> mockAudit(Map<String, Object> request, int clauseCount) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        // Copie : le corps reçu appartient à l'appelant, et il peut être immuable.
        Map<String, Object> body = new HashMap<>(request);
        auth = auth.andThen(routeToTenantProvider(body));
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "mock-audit",
                clauseCount);
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/standards/mock-audit")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (mock-audit)");
            }
            guard.recordSuccess(ctx.tenantId());
            return resp;
        } catch (RestClientException e) {
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible (mock-audit) : " + e.getMessage(), e);
        }
    }

    /**
     * Transcrit un fichier audio en texte via {@code POST /v1/ai/transcribe} (Whisper,
     * champ multipart {@code file}).
     *
     * <p>Cas d'usage : compte-rendu de Cercle de Qualité (§3.3). Jusqu'ici l'animateur
     * devait coller le texte de la réunion à la main — la capacité existait côté
     * ai-service mais n'était appelée par personne.
     *
     * <p>Le backend Whisper est opt-in côté ai-service : s'il n'est pas installé, la
     * passerelle répond 501 et l'appel remonte en {@link AiGatewayException} plutôt que
     * de fabriquer un faux texte.
     *
     * @param filename nom d'origine, utile au serveur pour déduire le format
     * @param language code langue optionnel (« fr », « en »…) ; {@code null} = détection
     */
    @SuppressWarnings("unchecked")
    public AiTranscriptionResult transcribe(String filename, byte[] audio, String language) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        if (audio == null || audio.length == 0) {
            throw new AiGatewayException("Fichier audio vide");
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        // La taille de l'audio sert de coût pour le quota (garde-fou LLM04) : une heure
        // d'enregistrement ne doit pas passer pour un appel aussi léger qu'un prompt.
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "transcribe", audio.length);
        guard.check(ctx);

        ByteArrayResource resource = new ByteArrayResource(audio) {
            @Override
            public String getFilename() {
                return filename == null || filename.isBlank() ? "audio" : filename;
            }
        };
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", resource);

        String uri = (language == null || language.isBlank())
                ? "/v1/ai/transcribe"
                : "/v1/ai/transcribe?language=" + language;
        try {
            Map<String, Object> resp = client.post()
                    .uri(uri)
                    .headers(auth)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null || resp.get("text") == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (transcribe)");
            }
            guard.recordSuccess(ctx.tenantId());
            return new AiTranscriptionResult(
                    String.valueOf(resp.get("text")),
                    resp.get("language") == null ? null : String.valueOf(resp.get("language")),
                    intValue(resp.get("duration_ms")));
        } catch (RestClientException e) {
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible (transcribe) : " + e.getMessage(), e);
        }
    }

    /**
     * Score de risque fournisseur explicable (§4.6, §6.5), via
     * {@code POST /v1/ai/predict/supplier-risk}.
     *
     * <p>Le modèle vivait dans {@code ai-service} sans aucun appelant : la promesse
     * « scoring de risque fournisseur, prédiction de défaillance, alertes proactives »
     * n'était donc pas tenue. Le calcul reste entièrement côté modèle ; l'engine se
     * contente de fournir les caractéristiques mesurées.
     *
     * @param features caractéristiques normalisées, dont les noms doivent appartenir à
     *                 ceux que le modèle connaît — une clé inconnue est rejetée en 422
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> predictSupplierRisk(Map<String, Double> features) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        if (features == null || features.isEmpty()) {
            throw new AiGatewayException("Aucune caractéristique à scorer");
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "supplier-risk",
                features.size());
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/predict/supplier-risk")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("features", features))
                    .retrieve()
                    .body(Map.class);
            if (resp == null || resp.get("score") == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (supplier-risk)");
            }
            guard.recordSuccess(ctx.tenantId());
            return resp;
        } catch (RestClientException e) {
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException(
                    "Passerelle IA indisponible (supplier-risk) : " + e.getMessage(), e);
        }
    }

    /**
     * Supprime la collection vectorielle d'un client désigné
     * ({@code DELETE /v1/ai/rag/collection}), en fin de contrat (ADR 0163).
     * Le client vient de l'argument et non du contexte : c'est l'éditeur qui
     * agit, depuis une tâche de fond sans client fixé. Ce n'est pas un appel de
     * modèle : ni garde-fou de débit, ni routage. Rend le nom de la collection
     * dont ai-service confirme la suppression ; toute autre réponse échoue.
     */
    @SuppressWarnings("unchecked")
    public String forgetRagCollection(UUID tenantId) {
        if (tenantId == null) {
            throw new AiGatewayException("Client désigné absent");
        }
        Consumer<HttpHeaders> auth = authHeaders(tenantId);
        try {
            Map<String, Object> resp = client.delete()
                    .uri("/v1/ai/rag/collection")
                    .headers(auth)
                    .retrieve()
                    .body(Map.class);
            if (resp == null || !Boolean.TRUE.equals(resp.get("deleted")) || resp.get("collection") == null) {
                throw new AiGatewayException("ai-service n'a pas confirmé la suppression de la collection");
            }
            return String.valueOf(resp.get("collection"));
        } catch (RestClientException e) {
            throw new AiGatewayException("Passerelle IA indisponible (rag/collection) : " + e.getMessage(), e);
        }
    }

    /**
     * Recherche web à sens unique pour la rédaction d'une procédure
     * ({@code POST /v1/ai/websearch/procedure}, ADR 0167). Le corps ne porte que des
     * codes de listes fermées : l'ai-service bâtit lui-même la requête et la refuse
     * si un code sort de ses listes. Ce n'est pas un appel de modèle : ni garde-fou
     * de débit, ni routage de fournisseur.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> webSearchProcedure(Map<String, Object> body) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/websearch/procedure")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (websearch)");
            }
            return resp;
        } catch (RestClientException e) {
            throw new AiGatewayException("Passerelle IA indisponible (websearch) : " + e.getMessage(), e);
        }
    }

    /**
     * Verse des documents du client à son corpus RAG ({@code POST /v1/ai/rag/ingest},
     * ADR 0046). La collection est celle du client du jeton, jamais d'un paramètre.
     * Indexation par plongements, pas de modèle génératif : ni garde-fou de débit,
     * ni routage.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> ragIngest(List<Map<String, Object>> sources) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/rag/ingest")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("sources", sources))
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (rag/ingest)");
            }
            return resp;
        } catch (RestClientException e) {
            throw new AiGatewayException("Passerelle IA indisponible (rag/ingest) : " + e.getMessage(), e);
        }
    }

    /**
     * Retire du corpus RAG du client les fragments d'un document, sauf ceux de la
     * source {@code keepSourceId} ({@code POST /v1/ai/rag/purge}) : les versions
     * qu'une version nouvellement indexée remplace. La collection est celle du client
     * du jeton ; le corps ne porte aucun client. Ni garde-fou de débit, ni routage,
     * comme l'indexation. Toute réponse autre qu'une purge confirmée échoue.
     */
    @SuppressWarnings("unchecked")
    public void ragPurge(String document, String keepSourceId) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        if (document == null || document.isBlank()) {
            // Une portée vide viserait toute la collection : l'ai-service la refuse, on ne l'envoie pas.
            throw new AiGatewayException("Document à purger absent");
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        Map<String, Object> body = new HashMap<>();
        body.put("document", document);
        body.put("keep_source_id", keepSourceId == null ? "" : keepSourceId);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/rag/purge")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null || !Boolean.TRUE.equals(resp.get("purged"))) {
                throw new AiGatewayException("ai-service n'a pas confirmé la purge (rag/purge)");
            }
        } catch (RestClientException e) {
            throw new AiGatewayException("Passerelle IA indisponible (rag/purge) : " + e.getMessage(), e);
        }
    }

    /**
     * Filtre chaque fragment d'invite avec le filtre anti-injection de la passerelle
     * ({@code POST /v1/ai/guard/screen}), sans appel de modèle : un verdict par
     * fragment, dans l'ordre. Ni garde-fou de débit, ni routage.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> screenPrompts(List<String> fragments) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/guard/screen")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("fragments", fragments))
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (guard/screen)");
            }
            return resp;
        } catch (RestClientException e) {
            throw new AiGatewayException("Passerelle IA indisponible (guard/screen) : " + e.getMessage(), e);
        }
    }

    /**
     * Les passages du corpus RAG du client, sans réponse rédigée
     * ({@code POST /v1/ai/rag/retrieve}). Aucun modèle n'est appelé : l'appelant
     * fonde sa propre invite sur ces passages, qui ne passent ainsi qu'une fois par un
     * fournisseur, avec les garde-fous de cette invite-là (§18.2 #4). Ni garde-fou de
     * débit, ni routage, comme l'indexation.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> ragRetrieve(String question, int topK) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        Map<String, Object> body = new HashMap<>();
        body.put("question", question);
        body.put("top_k", topK);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/rag/retrieve")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (rag/retrieve)");
            }
            return resp;
        } catch (HttpClientErrorException e) {
            throw new AiRequestRejectedException(
                    "Requête refusée par la passerelle IA (" + e.getStatusCode().value() + ")", e);
        } catch (RestClientException e) {
            throw new AiGatewayException("Passerelle IA indisponible (rag/retrieve) : " + e.getMessage(), e);
        }
    }

    /**
     * Interroge le corpus RAG du client ({@code POST /v1/ai/rag/query}). La réponse
     * est rédigée par un modèle : garde-fou de débit et fournisseur épinglé du client
     * (ADR 0102), comme tout appel de modèle.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> ragQuery(String question, int topK) {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        Map<String, Object> body = new HashMap<>();
        body.put("question", question);
        body.put("top_k", topK);
        auth = auth.andThen(routeToTenantProvider(body));
        AiCallContext ctx = new AiCallContext(TenantContext.getTenantId(), "rag-query",
                question == null ? 0 : question.length());
        guard.check(ctx);
        try {
            Map<String, Object> resp = client.post()
                    .uri("/v1/ai/rag/query")
                    .headers(auth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (rag/query)");
            }
            guard.recordSuccess(ctx.tenantId());
            return resp;
        } catch (RestClientException e) {
            if (e instanceof HttpClientErrorException http) {
                guard.recordSuccess(ctx.tenantId());
                throw new AiRequestRejectedException(
                        "Requête refusée par la passerelle IA (" + http.getStatusCode().value() + ")", e);
            }
            guard.recordFailure(ctx.tenantId());
            throw new AiGatewayException("Passerelle IA indisponible (rag/query) : " + e.getMessage(), e);
        }
    }

    /**
     * En-têtes d'authentification de l'appel, selon le mode configuré. Centralisé ici :
     * chaque point d'appel posait auparavant {@code X-Dev-Claims} en dur, si bien
     * qu'aucun n'était utilisable en configuration de production.
     *
     * <p>En mode {@code bearer}, le jeton est obtenu <b>avant</b> de rendre la main :
     * un défaut de configuration doit interrompre l'appel en amont (fail-closed),
     * jamais au milieu de l'écriture de la requête.
     */
    private Consumer<HttpHeaders> authHeaders(UUID tenantId) {
        return switch (authMode) {
            case DEV_CLAIMS -> {
                String claims = devClaims(tenantId);
                yield headers -> headers.add("X-Dev-Claims", claims);
            }
            case BEARER -> {
                String token = tokenProvider.getToken();
                yield headers -> {
                    headers.add(HttpHeaders.AUTHORIZATION, "Bearer " + token);
                    // Un jeton client_credentials représente une machine : il ne porte
                    // aucun tenant. Le tenant vient donc du TenantContext — donc du JWT
                    // utilisateur d'origine — et l'ai-service ne croit cet en-tête que
                    // d'un client de service déclaré de confiance (ADR 0048).
                    headers.add("X-Tenant-Id", tenantId.toString());
                };
            }
        };
    }

    /**
     * Les fournisseurs LLM de l'ai-service et, pour chacun, s'il est configuré
     * ({@code GET /v1/ai/providers}). Sert au paramétrage du tenant, pas à un appel
     * de modèle : ni garde-fou de débit, ni routage.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> providers() {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        Consumer<HttpHeaders> auth = authHeaders(UUID.fromString(TenantContext.getTenantId()));
        try {
            Map<String, Object> resp = client.get()
                    .uri("/v1/ai/providers")
                    .headers(auth)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                throw new AiGatewayException("Réponse vide de la passerelle IA (providers)");
            }
            return resp;
        } catch (RestClientException e) {
            throw new AiGatewayException("Passerelle IA indisponible (providers) : " + e.getMessage(), e);
        }
    }

    /**
     * Impose au corps d'un appel LLM le fournisseur du tenant courant (ADR 0102).
     * Sans politique, aucun champ : l'ai-service applique le défaut de la plateforme.
     * Un fournisseur posé par l'appelant est écrasé — la politique du tenant prime.
     * Une erreur de lecture de la politique interrompt l'appel (fail-closed).
     *
     * <p>Rend les en-têtes des clés de fournisseur du tenant (ADR 0169) : celle du
     * fournisseur épinglé seulement, ou, sans politique, celle de chaque fournisseur
     * externe que l'ai-service pourrait choisir. Une clé enregistrée mais illisible
     * interrompt l'appel : il ne part pas sous un autre compte que celui choisi.
     */
    private Consumer<HttpHeaders> routeToTenantProvider(Map<String, Object> body) {
        UUID tenantId = UUID.fromString(TenantContext.getTenantId());
        Optional<AiProvider> pinned = providerResolver.providerFor(tenantId);
        pinned.ifPresent(p -> body.put("provider", p.wireName()));
        Map<AiProvider, String> keys;
        try {
            keys = keyResolver.keysFor(tenantId, pinned);
        } catch (AiKeyVaultUnavailableException | IllegalStateException | IllegalArgumentException e) {
            // Jamais le message d'origine : il pourrait décrire le chiffré.
            throw new AiGatewayException("Clé de fournisseur d'IA enregistrée mais illisible");
        }
        return headers -> keys.forEach((provider, key) -> headers.set(keyHeader(provider), key));
    }

    /** Le nom d'en-tête sous lequel l'ai-service attend la clé de ce fournisseur. */
    static String keyHeader(AiProvider provider) {
        return switch (provider) {
            case MISTRAL -> "X-Provider-Key-Mistral";
            case ANTHROPIC -> "X-Provider-Key-Anthropic";
            case OLLAMA -> throw new IllegalArgumentException("le modèle local n'a pas de clé");
        };
    }

    private String devClaims(UUID tenantId) {
        try {
            // En dev, l'en-tête tient lieu du jeton client_credentials du moteur : il se
            // déclare donc client de service, comme ce jeton en production, faute de quoi
            // les routes réservées au moteur (corpus RAG) lui répondraient 403.
            return objectMapper.writeValueAsString(Map.of(
                    "sub", SERVICE_SUBJECT.toString(),
                    "tid", tenantId.toString(),
                    "roles", List.of("quality_manager"),
                    "service_client", true));
        } catch (Exception e) {
            throw new AiGatewayException("Sérialisation des claims impossible", e);
        }
    }

    private int intValue(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }
}
