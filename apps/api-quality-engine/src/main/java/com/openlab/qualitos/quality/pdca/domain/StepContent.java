package com.openlab.qualitos.quality.pdca.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Ce que l'on consigne dans une étape, selon sa phase (ADR 0178) : la cause en
 * PLAN, l'action en DO, la mesure en CHECK, la décision en ACT. Un champ non
 * renseigné est nul ; un texte vide vaut non renseigné.
 */
public record StepContent(
        String mainCause,
        String comments,
        String actionTaken,
        LocalDate implementedOn,
        BigDecimal baselineValue,
        BigDecimal targetValue,
        BigDecimal measuredValue,
        String measureUnit,
        ActDecision actDecision,
        String followUp
) {

    public static final int MAX_TEXT = 4000;
    public static final int MAX_UNIT = 20;

    /** Format des mesures : 14 chiffres avant la virgule, 4 après. */
    private static final int MAX_INTEGER_DIGITS = 14;
    private static final int MAX_DECIMALS = 4;

    public static final StepContent EMPTY =
            new StepContent(null, null, null, null, null, null, null, null, null, null);

    private static final Map<PdcaPhase, Set<String>> FIELDS = Map.of(
            PdcaPhase.PLAN, Set.of("mainCause", "comments"),
            PdcaPhase.DO, Set.of("actionTaken", "implementedOn"),
            PdcaPhase.CHECK, Set.of("baselineValue", "targetValue", "measuredValue", "measureUnit", "comments"),
            PdcaPhase.ACT, Set.of("actDecision", "followUp"));

    public StepContent {
        mainCause = text("mainCause", mainCause, MAX_TEXT);
        comments = text("comments", comments, MAX_TEXT);
        actionTaken = text("actionTaken", actionTaken, MAX_TEXT);
        followUp = text("followUp", followUp, MAX_TEXT);
        measureUnit = text("measureUnit", measureUnit, MAX_UNIT);
        requireStorable("baselineValue", baselineValue);
        requireStorable("targetValue", targetValue);
        requireStorable("measuredValue", measuredValue);
    }

    /** Refuse un champ qui n'est pas de cette phase, plutôt que de l'ignorer en silence. */
    void requireFits(PdcaPhase phase) {
        filled().keySet().stream()
                .filter(name -> !FIELDS.get(phase).contains(name))
                .findFirst()
                .ifPresent(name -> {
                    throw new PdcaStepContentException(
                            "Field '" + name + "' does not belong to a " + phase + " step");
                });
    }

    /**
     * Le sens se lit du départ vers la cible : sous le départ, il faut descendre
     * jusqu'à elle ; au-dessus, monter. Départ et cible égaux : on doit y être.
     */
    MeasureResult result() {
        if (baselineValue == null || targetValue == null || measuredValue == null) {
            return MeasureResult.PENDING;
        }
        int direction = targetValue.compareTo(baselineValue);
        int gap = measuredValue.compareTo(targetValue);
        boolean reached = direction == 0 ? gap == 0 : direction > 0 ? gap >= 0 : gap <= 0;
        return reached ? MeasureResult.REACHED : MeasureResult.NOT_REACHED;
    }

    private Map<String, Object> filled() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("mainCause", mainCause);
        values.put("comments", comments);
        values.put("actionTaken", actionTaken);
        values.put("implementedOn", implementedOn);
        values.put("baselineValue", baselineValue);
        values.put("targetValue", targetValue);
        values.put("measuredValue", measuredValue);
        values.put("measureUnit", measureUnit);
        values.put("actDecision", actDecision);
        values.put("followUp", followUp);
        values.values().removeIf(v -> v == null);
        return values;
    }

    private static String text(String name, String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.length() > max) {
            throw new PdcaStepContentException("Field '" + name + "' exceeds " + max + " characters");
        }
        return value;
    }

    /** Une mesure arrondie en silence pourrait passer la cible : on refuse ce que la base ne garde pas. */
    private static void requireStorable(String name, BigDecimal value) {
        if (value == null) {
            return;
        }
        BigDecimal exact = value.stripTrailingZeros();
        if (exact.scale() > MAX_DECIMALS || exact.precision() - exact.scale() > MAX_INTEGER_DIGITS) {
            throw new PdcaStepContentException("Field '" + name + "' accepts at most " + MAX_INTEGER_DIGITS
                    + " digits and " + MAX_DECIMALS + " decimals");
        }
    }
}
