package com.openlab.qualitos.quality.storyboard.domain;

import java.util.UUID;

/** Un indicateur en brouillon ou archivé ne se commente pas en revue. */
public class StoryboardKpiInactiveException extends RuntimeException {

    public StoryboardKpiInactiveException(UUID kpiId) {
        super("Indicateur non actif : " + kpiId);
    }
}
