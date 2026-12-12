package com.openlab.qualitos.quality.externalaccess.domain;

import java.time.DateTimeException;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

/**
 * L'échéance de l'accès d'un auditeur externe, vue du moteur (ADR 0159).
 *
 * <p>Elle est fixée par api-core et publiée dans le jeton ; le moteur la lit
 * seulement. Java pur : l'instant présent entre en paramètre.
 */
public final class ExternalAccessDeadline {

    /** Le rôle dont l'accès est borné. */
    public static final String ROLE = "external_auditor";

    /** La revendication du jeton qui porte l'instant de fin. */
    public static final String CLAIM = "access_until";

    private ExternalAccessDeadline() {
    }

    /**
     * La raison de refuser un jeton, ou rien s'il peut passer : un jeton
     * {@code external_auditor} sans échéance lisible, ou dont l'échéance est
     * atteinte, est refusé. Les autres rôles ne sont pas concernés.
     */
    public static Optional<String> refusal(Collection<String> roles, String claim, Instant now) {
        if (roles == null || !roles.contains(ROLE)) {
            return Optional.empty();
        }
        if (claim == null || claim.isBlank()) {
            return Optional.of("Votre accès d'auditeur externe n'a pas de date de fin : "
                    + "demandez à l'administrateur du client de la fixer.");
        }
        Instant fin;
        try {
            fin = Instant.parse(claim.strip());
        } catch (DateTimeException e) {
            return Optional.of("La date de fin de votre accès d'auditeur externe est illisible.");
        }
        if (!now.isBefore(fin)) {
            return Optional.of("Votre accès d'auditeur externe a pris fin.");
        }
        return Optional.empty();
    }
}
