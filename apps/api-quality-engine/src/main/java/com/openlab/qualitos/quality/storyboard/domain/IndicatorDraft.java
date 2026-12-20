package com.openlab.qualitos.quality.storyboard.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/**
 * Une ligne de storyboard préremplie depuis un KPI, pour un mois.
 *
 * <p><b>La valeur du mois</b> est celle des relevés dont la période COMMENCE dans
 * le mois (UTC). Un KPI mensuel en a un, et c'est lui. Un KPI plus fréquent
 * (quotidien, hebdomadaire, temps réel) en a plusieurs : la valeur est leur
 * MOYENNE, et {@code readings} dit combien. C'est l'agrégat que la revue
 * d'objectifs applique déjà ({@code ObjectivePeriodSeries}) : sommer fausserait
 * un taux, garder le dernier jetterait les autres. Un KPI moins fréquent
 * (trimestriel, annuel) n'a de relevé que le mois où sa période commence ; les
 * autres mois, la ligne est {@link Availability#NO_MEASUREMENT}.
 *
 * <p><b>Aucune valeur n'est inventée.</b> Un mois sans relevé laisse la valeur et
 * la tendance vides : à l'utilisateur de la saisir ou de retirer la ligne.
 *
 * <p><b>La tendance</b> est l'écart avec le mois mesuré précédent, calculé de la
 * même manière (moyenne s'il y a plusieurs relevés) : on compare des valeurs de
 * même nature. Sans mois mesuré avant, elle reste vide — un premier relevé n'est
 * pas « stable ».
 *
 * <p>Les textes suivent les formes que le récit sait vérifier : cible « ≥ x » ou
 * « ≤ x » selon le sens du KPI, tendance signée ou « stable », virgule décimale.
 */
public record IndicatorDraft(UUID kpiId, String label, String unit, String target,
                             String value, String trend, Availability availability,
                             int readings, String frequency) {

    /** Plafond du libellé d'une ligne de storyboard. */
    public static final int LABEL_MAX = 200;

    /** Une moyenne garde au moins deux décimales, ou la précision des relevés si elle est plus fine. */
    private static final int MIN_AVERAGE_SCALE = 2;

    public enum Availability { MEASURED, NO_MEASUREMENT }

    /**
     * @param inMonth       relevés commencés dans le mois choisi
     * @param previousMonth relevés du dernier mois mesuré avant lui (vide s'il n'y en a pas)
     */
    public static IndicatorDraft of(TrackedKpi kpi, List<KpiReading> inMonth, List<KpiReading> previousMonth) {
        String label = truncate(kpi.name() == null ? "" : kpi.name().strip());
        String unit = blankToNull(kpi.unit());
        String target = target(kpi);
        if (inMonth.isEmpty()) {
            return new IndicatorDraft(kpi.id(), label, unit, target, null, null,
                    Availability.NO_MEASUREMENT, 0, kpi.frequency());
        }
        BigDecimal value = average(inMonth);
        String trend = previousMonth.isEmpty() ? null : trend(value.subtract(average(previousMonth)), unit);
        return new IndicatorDraft(kpi.id(), label, unit, target, format(value), trend,
                Availability.MEASURED, inMonth.size(), kpi.frequency());
    }

    static String target(TrackedKpi kpi) {
        if (kpi.target() == null || kpi.direction() == null) {
            return null;
        }
        String sign = kpi.direction() == TrackedKpi.TargetDirection.LOWER_IS_BETTER ? "≤ " : "≥ ";
        return sign + format(kpi.target());
    }

    /** « +1,2 pt » pour un pourcentage (un écart de taux se compte en points), « -3 j », « stable ». */
    static String trend(BigDecimal delta, String unit) {
        if (delta.signum() == 0) {
            return "stable";
        }
        String sign = delta.signum() > 0 ? "+" : "-";
        String suffix = unit == null ? "" : "%".equals(unit) ? " pt" : " " + unit;
        return sign + format(delta.abs()) + suffix;
    }

    static BigDecimal average(List<KpiReading> readings) {
        if (readings.size() == 1) {
            return readings.get(0).value();
        }
        int scale = MIN_AVERAGE_SCALE;
        BigDecimal sum = BigDecimal.ZERO;
        for (KpiReading r : readings) {
            sum = sum.add(r.value());
            scale = Math.max(scale, Math.max(0, r.value().stripTrailingZeros().scale()));
        }
        return sum.divide(BigDecimal.valueOf(readings.size()), scale, RoundingMode.HALF_UP);
    }

    /** Sans zéros de traîne, virgule décimale : « 97,4 », « 26 ». */
    static String format(BigDecimal v) {
        BigDecimal s = v.stripTrailingZeros();
        if (s.scale() < 0) {
            s = s.setScale(0);
        }
        return s.toPlainString().replace('.', ',');
    }

    private static String truncate(String s) {
        return s.length() <= LABEL_MAX ? s : s.substring(0, LABEL_MAX).strip();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
