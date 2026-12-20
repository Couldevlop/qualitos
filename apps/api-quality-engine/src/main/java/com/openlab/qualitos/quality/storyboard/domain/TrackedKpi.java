package com.openlab.qualitos.quality.storyboard.domain;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Ce que le storyboard lit d'un indicateur : son nom, son unité, sa cible et le
 * sens dans lequel elle se lit. {@code target} peut manquer : un KPI sans cible
 * n'en reçoit pas d'inventée.
 *
 * @param frequency la fréquence déclarée du KPI, rendue telle quelle à l'écran
 *                  pour expliquer un mois sans relevé ; elle ne décide de rien
 */
public record TrackedKpi(UUID id, String name, String unit, TargetDirection direction,
                         BigDecimal target, boolean active, String frequency) {

    /** Sens de lecture de la cible. */
    public enum TargetDirection { HIGHER_IS_BETTER, LOWER_IS_BETTER }
}
