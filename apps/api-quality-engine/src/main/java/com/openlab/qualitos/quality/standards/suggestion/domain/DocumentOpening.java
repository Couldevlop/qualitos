package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Le titre d'un document suivi de ses premiers caractères : ce que l'on compare aux
 * exigences d'une norme pour proposer les plus proches (ADR 0181).
 *
 * <p>Mesuré le 28 décembre 2026 sur quatre procédures : le titre et 500 caractères
 * placent une exigence attendue parmi les trois premières dans les quatre cas ; le texte
 * entier, dans un seul. Les parenthèses du titre sont retirées parce qu'elles portent
 * souvent la référence de la norme, qui n'est pas le sujet du document.
 */
public record DocumentOpening(String title, String text) {

    static final int OPENING_CHARS = 500;
    /** La longueur de la colonne {@code documents.title}. */
    static final int MAX_TITLE = 255;
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern PARENTHESES = Pattern.compile("\\s*\\([^()]*\\)");

    public static DocumentOpening of(String title, List<String> pages) {
        String shown = collapse(title == null ? "" : title);
        if (shown.length() > MAX_TITLE) {
            shown = shown.substring(0, MAX_TITLE);
        }
        String body = collapse(String.join(" ", pages));
        String opening = body.length() <= OPENING_CHARS ? body : body.substring(0, OPENING_CHARS);
        String subject = PARENTHESES.matcher(shown).replaceAll("").strip();
        return new DocumentOpening(shown, subject.isEmpty() ? opening : subject + ". " + opening);
    }

    /** Le nom d'un fichier sans chemin ni extension : le titre que la GED lui donnera. */
    public static String titleOfFile(String fileName) {
        if (fileName == null) {
            return "";
        }
        String name = fileName.substring(Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\')) + 1);
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String collapse(String text) {
        return SPACES.matcher(text).replaceAll(" ").strip();
    }
}
