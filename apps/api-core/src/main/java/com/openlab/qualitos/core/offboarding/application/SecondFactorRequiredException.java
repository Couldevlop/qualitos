package com.openlab.qualitos.core.offboarding.application;

/** L'effacement exige un jeton portant la preuve d'un second facteur. */
public class SecondFactorRequiredException extends RuntimeException {
    public SecondFactorRequiredException() {
        super("Cette action exige une authentification à deux facteurs : effacer les données d'un client. "
                + "Reconnectez-vous avec votre code à usage unique.");
    }
}
