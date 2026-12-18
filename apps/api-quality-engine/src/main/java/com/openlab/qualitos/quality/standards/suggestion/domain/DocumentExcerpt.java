package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Ce que l'IA lira du document : les pages dans l'ordre, coupées au budget.
 *
 * <p>La passerelle borne la taille d'une requête : un long document est lu en
 * tête seulement, et {@link #truncated()} le dit — une conclusion « ce qui
 * manque » tirée d'un extrait se garde alors à ce titre.
 */
public record DocumentExcerpt(List<String> pages, boolean truncated) {

    public DocumentExcerpt {
        pages = List.copyOf(pages);
    }

    public static DocumentExcerpt fit(List<String> pages, int maxChars) {
        List<String> kept = new ArrayList<>();
        int used = 0;
        for (String raw : pages) {
            String page = raw == null ? "" : raw;
            if (used + page.length() <= maxChars) {
                kept.add(page);
                used += page.length();
                continue;
            }
            int room = maxChars - used;
            if (room > 0) {
                kept.add(page.substring(0, room));
            }
            return new DocumentExcerpt(kept, true);
        }
        return new DocumentExcerpt(kept, false);
    }
}
