package com.openlab.qualitos.quality.procedure.domain;

import java.util.Objects;

/**
 * Pourquoi une génération a échoué, sous la forme du refus qu'aurait rendu l'appel
 * synchrone : le fragment de type du problème ({@code procedure-ai-output},
 * {@code ai-gateway-unavailable}…), son statut HTTP et le message lu par un humain.
 *
 * @param type   le fragment identifiant l'erreur, jamais l'URL entière
 * @param status le statut HTTP qu'aurait porté le refus
 * @param detail le message affiché ; il ne nomme aucune ressource interne
 */
public record GenerationFailure(String type, int status, String detail) {

    /** Le plafond de la colonne {@code error_detail}. */
    public static final int DETAIL_MAX = 500;

    /** Une tâche restée en cours au-delà de son échéance : le moteur a redémarré pendant la rédaction. */
    public static final GenerationFailure INTERRUPTED = new GenerationFailure("procedure-generation-interrupted",
            503, "La rédaction a été interrompue avant d'aboutir. Relancez la génération.");

    public GenerationFailure {
        Objects.requireNonNull(type, "type");
        if (type.isBlank()) {
            throw new IllegalArgumentException("type d'échec vide");
        }
        detail = detail == null ? "" : detail.length() > DETAIL_MAX ? detail.substring(0, DETAIL_MAX) : detail;
    }
}
