package com.openlab.qualitos.iot.offboarding.web;

/**
 * 403 : l'éditeur est authentifié et habilité, il lui manque le second facteur
 * que l'action exige (CLAUDE.md §18.2 règle 5). Même message que le moteur
 * qualité.
 */
public class StepUpRequiredException extends RuntimeException {

    private final String action;

    public StepUpRequiredException(String action) {
        super("Cette action exige une authentification à deux facteurs : " + action
                + ". Reconnectez-vous avec votre code à usage unique.");
        this.action = action;
    }

    /** L'action refusée, exposée au client pour qu'il sache quoi reprendre après la reconnexion. */
    public String getAction() {
        return action;
    }
}
