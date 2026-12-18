package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.List;

/**
 * Ce que l'IA a conclu pour une clause cible, et sur quoi elle s'appuie.
 *
 * <p>Un verdict partiel sans « ce qui manque » ne dit pas à qui valide ce qu'il
 * accepte : il est refusé ici. {@code passagePage} est absent quand le format du
 * document ne connaît pas de pages (texte saisi, traitement de texte).
 */
public record Assessment(SuggestionVerdict verdict, int confidence, String justification,
                         String passage, Integer passagePage, List<String> missing,
                         boolean textTruncated) {

    public Assessment {
        if (verdict == null || verdict == SuggestionVerdict.DOES_NOT_FIT) {
            throw new IllegalArgumentException("Seuls « convient » et « partiel » font une suggestion");
        }
        if (confidence < 0 || confidence > 100) {
            throw new IllegalArgumentException("La confiance est un pourcentage");
        }
        if (justification == null || justification.isBlank()) {
            throw new IllegalArgumentException("Une suggestion dit pourquoi");
        }
        if (passage == null || passage.isBlank()) {
            throw new IllegalArgumentException("Une suggestion cite le passage qui l'appuie");
        }
        if (passagePage != null && passagePage < 1) {
            throw new IllegalArgumentException("Une page se compte à partir de 1");
        }
        missing = missing == null ? List.of()
                : missing.stream().filter(m -> m != null && !m.isBlank()).map(String::trim).toList();
        if (verdict == SuggestionVerdict.PARTIAL && missing.isEmpty()) {
            throw new IllegalArgumentException("Un verdict partiel dit ce qui manque");
        }
    }
}
