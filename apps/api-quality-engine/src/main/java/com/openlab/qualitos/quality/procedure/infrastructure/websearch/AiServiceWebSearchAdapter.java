package com.openlab.qualitos.quality.procedure.infrastructure.websearch;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.procedure.application.WebSearchPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Recherche web de la rédaction de procédure, par l'ai-service (ADR 0167). Le corps
 * transmis ne porte que des codes ; l'ai-service bâtit la requête et interroge son
 * SearXNG. Les résultats reviennent comme des données non fiables et sont nettoyés
 * une seconde fois ici : seules les adresses http(s) restent, le balisage et les
 * caractères de commande disparaissent, les longueurs sont bornées.
 *
 * <p>Une panne de la recherche rend une liste vide : le web enrichit la rédaction,
 * il ne la conditionne pas. Le refus d'un modèle, lui, reste fermé (ADR 0102) — ce
 * chemin n'appelle aucun modèle.
 */
@Component
public class AiServiceWebSearchAdapter implements WebSearchPort {

    static final int MAX_RESULTS = 8;
    static final int TITLE_MAX = 200;
    static final int SNIPPET_MAX = 500;
    static final int URL_MAX = 2000;

    private static final Logger log = LoggerFactory.getLogger(AiServiceWebSearchAdapter.class);
    private static final Pattern TAGS = Pattern.compile("<[^>]*>");
    private static final Pattern CONTROLS = Pattern.compile("[\\p{Cc}\\p{Cf}]");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private final AiGatewayClient ai;

    public AiServiceWebSearchAdapter(AiGatewayClient ai) {
        this.ai = ai;
    }

    @Override
    public List<WebResult> search(WebSearchQuery query) {
        if (query == null) {
            return List.of();
        }
        Map<String, Object> body = new HashMap<>();
        body.put("referentiels", query.referentialCodes() == null ? List.of() : query.referentialCodes());
        body.put("categorie", query.categoryCode());
        body.put("sous_categorie", query.subcategoryCode());
        body.put("secteur", query.sectorCode());
        body.put("type", query.typeCode());
        body.put("max_results", MAX_RESULTS);
        Map<String, Object> response;
        try {
            response = ai.webSearchProcedure(body);
        } catch (RuntimeException e) {
            log.warn("Recherche web indisponible pour la r\u00e9daction de proc\u00e9dure ({})", e.getClass().getSimpleName());
            return List.of();
        }
        Object raw = response == null ? null : response.get("results");
        if (!(raw instanceof List<?> results)) {
            return List.of();
        }
        List<WebResult> out = new ArrayList<>();
        for (Object o : results) {
            if (out.size() >= MAX_RESULTS) {
                break;
            }
            if (!(o instanceof Map<?, ?> m)) {
                continue;
            }
            String url = safeUrl(m.get("url"));
            if (url == null) {
                continue;
            }
            String title = clean(m.get("title"), TITLE_MAX);
            out.add(new WebResult(title.isEmpty() ? url : title, url, clean(m.get("snippet"), SNIPPET_MAX)));
        }
        return List.copyOf(out);
    }

    /** Texte réduit à du texte : sans balise, sans caractère de commande, borné. */
    static String clean(Object value, int max) {
        if (value == null) {
            return "";
        }
        String s = TAGS.matcher(String.valueOf(value)).replaceAll(" ");
        s = CONTROLS.matcher(s).replaceAll(" ");
        s = SPACES.matcher(s).replaceAll(" ").trim();
        if (s.length() > max) {
            int end = Character.isHighSurrogate(s.charAt(max - 1)) ? max - 1 : max;
            s = s.substring(0, end).trim();
        }
        return s;
    }

    /** Une adresse http(s) avec un hôte, ou rien : ni {@code javascript:}, ni {@code data:}, ni {@code file:}. */
    static String safeUrl(Object value) {
        if (value == null) {
            return null;
        }
        // strip() et non trim() : trim() retirerait en silence un caractère de
        // contrôle de bord, qui doit au contraire faire écarter l'adresse.
        String s = String.valueOf(value).strip();
        if (s.isEmpty() || s.length() > URL_MAX || CONTROLS.matcher(s).find()) {
            return null;
        }
        try {
            URI uri = new URI(s);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null || uri.getHost().isBlank()) {
                return null;
            }
            return s;
        } catch (URISyntaxException e) {
            return null;
        }
    }
}
