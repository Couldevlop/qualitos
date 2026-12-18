package com.openlab.qualitos.quality.procedure.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * L'empreinte SHA-256 du contenu : le titre et les sections, sérialisés dans un ordre
 * de clés FIXE. Une signature se lie à cette empreinte ; la calculer côté serveur,
 * sur une forme canonique, est ce qui permet de refuser une signature posée sur un
 * texte qui a changé depuis.
 *
 * <p>L'historique, les signatures et l'en-tête (organisation, code, date
 * d'application) n'y entrent pas, comme dans la maquette : ils décrivent le document,
 * ils ne sont pas ce qu'on approuve.
 */
public final class ContentFingerprint {

    private ContentFingerprint() {
    }

    public static String of(String titre, List<ProcedureSection> sections) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256")
                    .digest(canonical(titre, sections).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    /**
     * La forme canonique sur laquelle l'empreinte est calculée : c'est elle que la GED
     * reçoit avec une approbation scellée, pour recalculer l'empreinte (ADR 0168).
     */
    public static String canonical(String titre, List<ProcedureSection> sections) {
        StringBuilder b = new StringBuilder(4096);
        b.append("{\"t\":");
        str(b, titre);
        b.append(",\"s\":[");
        for (int i = 0; i < sections.size(); i++) {
            if (i > 0) {
                b.append(',');
            }
            section(b, sections.get(i));
        }
        b.append("]}");
        return b.toString();
    }

    private static void section(StringBuilder b, ProcedureSection s) {
        b.append("{\"id\":");
        str(b, s.id());
        b.append(",\"titre\":");
        str(b, s.titre());
        b.append(",\"type\":");
        str(b, s.type().json());
        switch (s.type()) {
            case TEXT -> { b.append(",\"paras\":"); strings(b, s.paras()); }
            case LIST -> { b.append(",\"items\":"); strings(b, s.items()); }
            case TABLE -> {
                b.append(",\"cols\":");
                strings(b, s.cols());
                b.append(",\"rows\":[");
                for (int i = 0; i < s.rows().size(); i++) {
                    if (i > 0) {
                        b.append(',');
                    }
                    strings(b, s.rows().get(i));
                }
                b.append(']');
            }
            case STEPS -> {
                b.append(",\"declencheur\":");
                str(b, s.declencheur());
                b.append(",\"steps\":[");
                for (int i = 0; i < s.steps().size(); i++) {
                    if (i > 0) {
                        b.append(',');
                    }
                    ProcedureStep st = s.steps().get(i);
                    b.append("{\"activite\":");
                    str(b, st.activite());
                    b.append(",\"responsable\":");
                    str(b, st.responsable());
                    b.append(",\"type\":");
                    str(b, st.type().json());
                    b.append(",\"non\":").append(st.non());
                    b.append(",\"description\":");
                    str(b, st.description());
                    b.append(",\"entree\":");
                    str(b, st.entree());
                    b.append(",\"sortie\":");
                    str(b, st.sortie());
                    b.append(",\"enregistrement\":");
                    str(b, st.enregistrement());
                    b.append('}');
                }
                b.append(']');
            }
            case TURTLE -> {
                Turtle t = s.turtle();
                b.append(",\"entrees\":");
                strings(b, t.entrees());
                b.append(",\"sorties\":");
                strings(b, t.sorties());
                b.append(",\"ressources\":");
                strings(b, t.ressources());
                b.append(",\"methodes\":");
                strings(b, t.methodes());
                b.append(",\"competences\":");
                strings(b, t.competences());
            }
            default -> {
                // Organigramme, historique, approbation : calculés, sans contenu propre.
            }
        }
        b.append('}');
    }

    private static void strings(StringBuilder b, List<String> values) {
        b.append('[');
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                b.append(',');
            }
            str(b, values.get(i));
        }
        b.append(']');
    }

    static void str(StringBuilder b, String v) {
        b.append('"');
        String s = v == null ? "" : v;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
                }
            }
        }
        b.append('"');
    }
}
