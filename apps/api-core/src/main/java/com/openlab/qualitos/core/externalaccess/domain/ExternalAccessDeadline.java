package com.openlab.qualitos.core.externalaccess.domain;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Optional;

/**
 * L'échéance de l'accès d'un auditeur externe (ADR 0159, CLAUDE.md §16 :
 * « accès limité dans le temps »).
 *
 * <p>Java pur : la date du jour et l'instant présent entrent en paramètre.
 */
public final class ExternalAccessDeadline {

    /** Le rôle dont l'accès est borné. */
    public static final String ROLE = "external_auditor";

    /** La revendication du jeton qui porte l'instant de fin. */
    public static final String CLAIM = "access_until";

    private ExternalAccessDeadline() {
    }

    /**
     * L'instant où prend fin un accès qui vaut jusqu'au {@code endsOn} inclus :
     * le lendemain à 00:00 UTC. Calculé ici seulement.
     */
    public static Instant endOf(LocalDate endsOn) {
        return endsOn.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    /**
     * L'échéance à retenir pour un membre qui portera {@code roles}.
     *
     * @param requested la date de fin saisie, ou {@code null}
     * @param current   l'échéance déjà posée sur le membre, ou {@code null}
     * @return vide si le membre n'est pas auditeur externe — son échéance
     *         éventuelle est alors à effacer
     * @throws ExternalAccessDeadlineException si le rôle est donné sans date, ou
     *                                         avec une date passée
     */
    public static Optional<Instant> resolve(Collection<String> roles, LocalDate requested, Instant current,
                                            LocalDate today) {
        if (roles == null || !roles.contains(ROLE)) {
            return Optional.empty();
        }
        if (requested == null) {
            if (current == null) {
                throw new ExternalAccessDeadlineException(
                        "Un auditeur externe a une date de fin d'accès : indiquez-la.");
            }
            return Optional.of(current);
        }
        if (requested.isBefore(today)) {
            throw new ExternalAccessDeadlineException("La date de fin d'accès ne peut pas être passée.");
        }
        return Optional.of(endOf(requested));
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
