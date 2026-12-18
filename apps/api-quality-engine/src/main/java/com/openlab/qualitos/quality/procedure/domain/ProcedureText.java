package com.openlab.qualitos.quality.procedure.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Le nettoyage commun des textes d'une procédure : caractères de contrôle retirés
 * (sauf saut de ligne et tabulation), espaces de bord ôtés, longueur bornée.
 *
 * <p>Un texte trop long est REFUSÉ, pas tronqué : couper sans le dire ferait signer
 * un document différent de celui qu'on croit avoir écrit.
 */
public final class ProcedureText {

    public static final int TITLE = 300;
    public static final int CELL = 2000;
    public static final int PARAGRAPH = 6000;
    public static final int MESSAGE = 2000;
    public static final int CONTEXT = 4000;
    public static final int MAX_ITEMS = 100;

    private ProcedureText() {
    }

    public static String clean(String value, int max, String field) {
        if (value == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(value.length());
        value.codePoints().forEach(c -> {
            if (c == '\n' || c == '\t' || !Character.isISOControl(c)) {
                b.appendCodePoint(c);
            }
        });
        String r = b.toString().strip();
        if (r.length() > max) {
            throw new ProcedureValidationException(
                    "Texte trop long (" + field + " : " + max + " caractères au plus).");
        }
        return r;
    }

    public static List<String> cleanAll(List<String> values, int max, String field) {
        if (values == null) {
            return List.of();
        }
        if (values.size() > MAX_ITEMS) {
            throw new ProcedureValidationException(
                    "Trop d'éléments (" + field + " : " + MAX_ITEMS + " au plus).");
        }
        List<String> out = new ArrayList<>(values.size());
        for (String v : values) {
            out.add(clean(v, max, field));
        }
        return List.copyOf(out);
    }
}
