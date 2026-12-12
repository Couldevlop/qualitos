package com.openlab.qualitos.quality.delegation.domain;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Ce qu'une requête déléguée ne fait jamais sur le moteur, quels que soient les
 * droits du rôle de la session (ADR 0158 §5).
 *
 * <ul>
 *   <li>Sous un accord de lecture, rien qui écrive : seules {@code GET},
 *       {@code HEAD} et {@code OPTIONS} passent.</li>
 *   <li>Les surfaces qui permettraient à un délégué d'étendre son propre accès
 *       ou d'exfiltrer en continu sont fermées : matrice des droits, clés
 *       d'API, webhooks, modules du client, surface de la plateforme.</li>
 * </ul>
 */
public final class DelegatedRequestPolicy {

    /** Préfixes fermés à toute session déléguée, même en intervention. */
    public static final List<String> CLOSED_PREFIXES = List.of(
            "/api/v1/authz",
            "/api/v1/api-keys",
            "/api/v1/webhooks",
            "/api/v1/tenant-modules",
            "/api/v1/platform");

    private DelegatedRequestPolicy() {
    }

    /** Vrai si la méthode écrit. */
    public static boolean isWrite(String method) {
        String m = method == null ? "" : method.toUpperCase(Locale.ROOT);
        return !(m.equals("GET") || m.equals("HEAD") || m.equals("OPTIONS"));
    }

    /**
     * Vrai si le chemin BRUT de la requête n'est pas sous sa forme canonique :
     * encodage ({@code %2F}, {@code %2e}…), paramètre de chemin ({@code ;}),
     * barre doublée, oblique inverse ou segment {@code .} / {@code ..}. Une
     * requête déléguée n'a aucune raison légitime d'écrire son chemin ainsi, et
     * c'est la forme qu'on prendrait pour faire manquer la liste des surfaces
     * fermées : elle est refusée plutôt que normalisée.
     */
    public static boolean isNonCanonical(String rawPath) {
        if (rawPath == null || rawPath.isEmpty()) {
            return false;
        }
        return rawPath.indexOf('%') >= 0 || rawPath.indexOf(';') >= 0 || rawPath.indexOf('\\') >= 0
                || rawPath.contains("//") || rawPath.contains("/./") || rawPath.contains("/../")
                || rawPath.endsWith("/.") || rawPath.endsWith("/..");
    }

    /** La raison du refus, ou rien si la requête peut passer. */
    public static Optional<String> refusal(DelegationScope scope, String method, String path) {
        if (isNonCanonical(path)) {
            return Optional.of("Adresse non canonique : refusée en session déléguée.");
        }
        String chemin = path == null ? "" : path.toLowerCase(Locale.ROOT);
        for (String prefixe : CLOSED_PREFIXES) {
            if (chemin.equals(prefixe) || chemin.startsWith(prefixe + "/")) {
                return Optional.of("Cette fonction n'est pas ouverte en session déléguée.");
            }
        }
        if (isWrite(method) && !scope.permitsWrite()) {
            return Optional.of("Ce client vous a accordé la lecture, pas l'intervention.");
        }
        return Optional.empty();
    }
}
