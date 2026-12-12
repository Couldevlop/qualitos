package com.openlab.qualitos.core.delegation.domain;

/**
 * Ce qu'une session déléguée permet, recopié de l'accord du client.
 *
 * <p>Chaque portée correspond à un rôle métier fixe, attribué par le serveur et
 * jamais lu dans un jeton (ADR 0158 §5). Un rôle d'administration n'en fait
 * jamais partie : un délégué ne doit pas pouvoir élargir son propre accès.
 */
public enum DelegationScope {

    /** Le délégué consulte : rôle {@code auditor}, aucune écriture. */
    READ("auditor"),

    /** Le délégué intervient : rôle {@code quality_manager}, borné par la matrice du client. */
    INTERVENE("quality_manager");

    private final String businessRole;

    DelegationScope(String businessRole) {
        this.businessRole = businessRole;
    }

    /** Le rôle métier, au format du realm, que porte une session de cette portée. */
    public String businessRole() {
        return businessRole;
    }

    /** Vrai si la portée autorise une requête qui écrit. */
    public boolean permitsWrite() {
        return this == INTERVENE;
    }
}
