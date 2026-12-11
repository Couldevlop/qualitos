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
    static final List<String> CLOSED_PREFIXES = List.of(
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

    /** La raison du refus, ou rien si la requête peut passer. */
    public static Optional<String> refusal(DelegationScope scope, String method, String path) {
        String chemin = path == null ? "" : path;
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
