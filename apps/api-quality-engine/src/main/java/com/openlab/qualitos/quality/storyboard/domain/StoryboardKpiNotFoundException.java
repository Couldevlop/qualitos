package com.openlab.qualitos.quality.storyboard.domain;

import java.util.UUID;

/** Indicateur inconnu, ou d'un autre client : les deux se disent de la même façon. */
public class StoryboardKpiNotFoundException extends RuntimeException {

    public StoryboardKpiNotFoundException(UUID kpiId) {
        super("Indicateur introuvable : " + kpiId);
    }
}
