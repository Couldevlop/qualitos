package com.openlab.qualitos.core.delegation.web;

/** L'en-tête qui porte le jeton de délégation, à côté du jeton Keycloak (ADR 0158 §1). */
public final class DelegationHeaders {

    public static final String DELEGATION = "X-Qualitos-Delegation";

    private DelegationHeaders() {
    }
}
