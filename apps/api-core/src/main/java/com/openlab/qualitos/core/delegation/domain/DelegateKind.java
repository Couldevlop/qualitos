package com.openlab.qualitos.core.delegation.domain;

/**
 * Qui entre chez le client : un cabinet partenaire, ou l'équipe de l'éditeur.
 *
 * <p>Les deux suivent le même chemin (consentement du client, terme, piste
 * d'audit) ; seul le libellé montré au client diffère (ADR 0158 §7).
 */
public enum DelegateKind {
    PARTNER,
    PUBLISHER
}
