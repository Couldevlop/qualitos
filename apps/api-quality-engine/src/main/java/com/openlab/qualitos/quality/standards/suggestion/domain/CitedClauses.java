package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les numéros de clause qu'un document cite dans son titre et ses premières lignes, dans
 * l'ordre où il les cite (ADR 0181).
 *
 * <p>Dans le titre, un numéro suffit : « 7.2 Compétences ». Dans le texte, il doit être
 * annoncé (« clause 7.2 », « § 8.5.2 »), sans quoi la numérotation des chapitres du document
 * passerait pour celle de la norme. Un numéro de version n'est jamais une clause.
 */
public record CitedClauses(List<String> codes) {

    private static final String CODE = "((?:[A-Z]\\.)?\\d{1,3}(?:\\.\\d{1,3})+)(?![\\p{L}\\d]|\\.\\d)";
    private static final Pattern IN_TITLE = Pattern.compile("(?<![\\p{L}\\d.])" + CODE);
    private static final Pattern ANNOUNCED = Pattern.compile(
            "(?:§|(?<!\\p{L})(?i:clauses?|articles?|exigences?|requirements?|paragraphes?))\\s?" + CODE);
    private static final Pattern VERSION_BEFORE =
            Pattern.compile("(?<!\\p{L})(?:version|vers|v|rev|rév|révision|revision)\\.?[ _]?$");
    /** Ce qu'on relit avant un numéro pour savoir s'il s'agit d'une version. */
    private static final int LOOK_BACK = 12;

    public static CitedClauses in(DocumentOpening opening) {
        Set<String> codes = new LinkedHashSet<>();
        Matcher title = IN_TITLE.matcher(opening.title());
        while (title.find()) {
            String before = opening.title().substring(Math.max(0, title.start() - LOOK_BACK), title.start());
            if (!VERSION_BEFORE.matcher(before.toLowerCase(Locale.ROOT)).find()) {
                codes.add(title.group(1));
            }
        }
        Matcher text = ANNOUNCED.matcher(opening.text());
        while (text.find()) {
            codes.add(text.group(1));
        }
        return new CitedClauses(List.copyOf(codes));
    }

    /** Vrai si l'exigence est la clause citée, ou l'une de celles qu'elle contient. */
    public static boolean covers(String cited, String requirementCode) {
        return requirementCode.equals(cited) || requirementCode.startsWith(cited + ".");
    }
}
