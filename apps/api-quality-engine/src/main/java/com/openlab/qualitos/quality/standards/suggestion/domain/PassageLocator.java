package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Retrouve, dans le texte du document, le passage que l'IA cite.
 *
 * <p>C'est le garde-fou contre la citation inventée : un passage introuvable
 * dans le document n'appuie rien, et la suggestion qui s'en réclame est écartée.
 * La page n'est jamais celle que l'IA annonce : c'est celle où le passage se
 * trouve réellement.
 *
 * <p>La comparaison ignore la casse, les blancs, les guillemets et les
 * apostrophes typographiques ; une citation abrégée par des points de
 * suspension doit retrouver chacun de ses fragments, dans l'ordre, sur la même page.
 *
 * <p>Une référence entre parenthèses que l'IA ajoute après la citation, comme
 * « (§1) », n'est pas du texte du document : elle est retirée, et le reste doit
 * toujours se trouver mot pour mot.
 */
public final class PassageLocator {

    /** En deçà, une « citation » ne prouve rien : trois mots se retrouvent partout. */
    static final int MIN_QUOTE_CHARS = 12;

    private static final Pattern ELLIPSIS = Pattern.compile("…|\\.\\.\\.");
    private static final Pattern TRAILING_REFERENCE = Pattern.compile(
            "\\((?:§|\\d|(?:p|pages?|sections?|articles?|chapitres?|clauses?|annexes?)\\b)[^()]{0,100}\\)[\\s.»”\"]*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern BLANKS = Pattern.compile("\\s+");

    private PassageLocator() {
    }

    /** Une citation retrouvée : l'index (à partir de 0) de sa page, et son texte sans référence ajoutée. */
    public record Located(int page, String quote) {
    }

    /**
     * La citation telle qu'écrite, sinon sans la référence que l'IA lui a ajoutée ;
     * vide si le document ne la porte pas.
     */
    public static Optional<Located> locate(List<String> pages, String quote) {
        if (quote == null) {
            return Optional.empty();
        }
        String bare = TRAILING_REFERENCE.matcher(quote).replaceFirst("");
        for (String candidate : List.of(quote, bare)) {
            int page = pageOf(pages, candidate);
            if (page >= 0) {
                return Optional.of(new Located(page, candidate.strip()));
            }
        }
        return Optional.empty();
    }

    /** L'index (à partir de 0) de la première page qui porte la citation, ou -1. */
    static int pageOf(List<String> pages, String quote) {
        List<String> fragments = fragments(quote);
        if (fragments.isEmpty()) {
            return -1;
        }
        for (int i = 0; i < pages.size(); i++) {
            if (containsInOrder(normalize(pages.get(i)), fragments)) {
                return i;
            }
        }
        return -1;
    }

    static List<String> fragments(String quote) {
        if (quote == null) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        int total = 0;
        for (String part : ELLIPSIS.split(quote)) {
            String fragment = normalize(part);
            if (!fragment.isEmpty()) {
                out.add(fragment);
                total += fragment.length();
            }
        }
        return total < MIN_QUOTE_CHARS ? List.of() : out;
    }

    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String t = text.replace('’', '\'').replace('‘', '\'')
                .replace('«', ' ').replace('»', ' ').replace('"', ' ')
                .replace('“', ' ').replace('”', ' ')
                .replace('[', ' ').replace(']', ' ');
        return BLANKS.matcher(t).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
    }

    private static boolean containsInOrder(String page, List<String> fragments) {
        int from = 0;
        for (String fragment : fragments) {
            int at = page.indexOf(fragment, from);
            if (at < 0) {
                return false;
            }
            from = at + fragment.length();
        }
        return true;
    }
}
