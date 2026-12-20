package com.openlab.qualitos.quality.storyboard.domain;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.regex.Pattern;

/**
 * Le mois d'un storyboard, saisi « MM/AAAA » (« 05/2026 »).
 *
 * <p>Le mois se découpe en UTC, du 1er à minuit au 1er du mois suivant, exclu :
 * c'est le découpage des relevés de KPI partout ailleurs (le relevé est daté au
 * jour saisi, à minuit UTC, et la revue d'objectifs range les relevés par mois
 * UTC). Un autre fuseau ferait glisser le relevé du 1er dans le mois d'avant.
 *
 * <p>Le libellé reste « 05/2026 » : c'est lui que lit le modèle de langue, et
 * c'est celui que l'utilisateur a choisi.
 */
public record StoryboardMonth(YearMonth month) {

    /** Format accepté, pour le contrôle de la requête comme pour l'analyse. */
    public static final String FORMAT = "^(0[1-9]|1[0-2])/[0-9]{4}$";

    private static final Pattern PATTERN = Pattern.compile(FORMAT);

    public StoryboardMonth {
        if (month == null) {
            throw new InvalidStoryboardMonthException(null);
        }
    }

    /** Lit « MM/AAAA » ; tout autre texte est refusé, rien n'est deviné. */
    public static StoryboardMonth parse(String text) {
        String t = text == null ? "" : text.strip();
        if (!PATTERN.matcher(t).matches()) {
            throw new InvalidStoryboardMonthException(text);
        }
        int m = Integer.parseInt(t.substring(0, 2));
        int y = Integer.parseInt(t.substring(3));
        return new StoryboardMonth(YearMonth.of(y, m));
    }

    /** « 05/2026 ». */
    public String label() {
        return String.format("%02d/%04d", month.getMonthValue(), month.getYear());
    }

    /** Le 1er du mois à minuit UTC, inclus. */
    public Instant start() {
        return month.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    /** Le 1er du mois suivant à minuit UTC, exclu. */
    public Instant end() {
        return month.plusMonths(1).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    /** Le mois UTC dans lequel tombe un instant. */
    public static StoryboardMonth containing(Instant instant) {
        return new StoryboardMonth(YearMonth.from(instant.atZone(ZoneOffset.UTC)));
    }
}
