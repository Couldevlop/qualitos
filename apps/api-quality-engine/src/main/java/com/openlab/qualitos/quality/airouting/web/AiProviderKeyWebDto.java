package com.openlab.qualitos.quality.airouting.web;

import jakarta.validation.constraints.NotNull;

/**
 * Corps d'une saisie de clé de fournisseur (ADR 0169). Le fournisseur est dans le
 * chemin ; la forme de la clé est vérifiée par le domaine, dont le refus ne cite
 * jamais la valeur. {@link #toString()} la masque.
 */
public record AiProviderKeyWebDto(@NotNull String apiKey) {

    @Override
    public String toString() {
        return "AiProviderKeyWebDto[apiKey=****]";
    }
}
