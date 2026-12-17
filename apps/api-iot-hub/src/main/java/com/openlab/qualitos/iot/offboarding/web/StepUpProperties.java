package com.openlab.qualitos.iot.offboarding.web;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Ce que le hub accepte comme preuve qu'un second facteur a été présenté :
 * mêmes clés ({@code qualitos.security.step-up.*}) et mêmes valeurs par défaut
 * que {@code StepUpProperties} du moteur qualité, pour qu'un jeton ouvre les
 * mêmes portes des deux côtés.
 *
 * <p>{@code enforced} vaut {@code true} par défaut : un interrupteur de
 * sécurité dont le défaut est « ouvert » finit par rester ouvert.
 */
@Component
@ConfigurationProperties(prefix = "qualitos.security.step-up")
public class StepUpProperties {

    private boolean enforced = true;

    /** Niveaux d'authentification ({@code acr}) qui valent second facteur. */
    private List<String> acceptedAcr = new ArrayList<>(List.of("2", "3", "gold", "mfa"));

    /** Méthodes d'authentification ({@code amr}, RFC 8176) qui valent second facteur. */
    private List<String> acceptedAmr =
            new ArrayList<>(List.of("otp", "mfa", "hwk", "swk", "face", "fpt", "iris"));

    public boolean isEnforced() { return enforced; }
    public void setEnforced(boolean enforced) { this.enforced = enforced; }

    public List<String> getAcceptedAcr() { return acceptedAcr; }
    public void setAcceptedAcr(List<String> acceptedAcr) { this.acceptedAcr = acceptedAcr; }

    public List<String> getAcceptedAmr() { return acceptedAmr; }
    public void setAcceptedAmr(List<String> acceptedAmr) { this.acceptedAmr = acceptedAmr; }
}
