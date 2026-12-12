package com.openlab.qualitos.quality.delegation.domain;

import java.util.Locale;

/**
 * Ce qu'une session déléguée permet, tel qu'{@code api-core} l'a vérifié
 * (ADR 0158 §5).
 *
 * <p>Chaque portée donne un rôle métier fixe du client, attribué ici et jamais
 * lu dans un jeton. Aucun rôle d'administration n'en fait partie.
 */
public enum DelegationScope {

    /** Lecture seule étendue (§16) : rôle {@code auditor}. */
    READ("AUDITOR"),

    /** Intervention : rôle {@code quality_manager}, borné par la matrice du client. */
    INTERVENE("QUALITY_MANAGER");

    private final String role;

    DelegationScope(String role) {
        this.role = role;
    }

    /** L'autorité Spring du rôle métier, {@code ROLE_AUDITOR} par exemple. */
    public String authority() {
        return "ROLE_" + role.toUpperCase(Locale.ROOT);
    }

    public boolean permitsWrite() {
        return this == INTERVENE;
    }
}
