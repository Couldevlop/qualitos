package com.openlab.qualitos.quality.standards.suggestion.domain;

/**
 * Une clause d'une norme, désignée comme le catalogue de correspondances la
 * désigne : par le code de la norme ({@code iso-9001}) et celui de la clause
 * ({@code 5.2}). Le catalogue désigne aussi, sous la même forme, une exigence par
 * son code : {@code 8.5.2} est une exigence de la clause 8.5 dans {@code iso-9001},
 * une clause dans {@code as9100}.
 */
public record ClauseKey(String standardCode, String clauseCode) {

    public ClauseKey {
        if (standardCode == null || standardCode.isBlank() || clauseCode == null || clauseCode.isBlank()) {
            throw new IllegalArgumentException("Une clause se désigne par sa norme et son code");
        }
    }
}
