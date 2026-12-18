package com.openlab.qualitos.quality.procedure.application;

import com.openlab.qualitos.quality.procedure.domain.ProcedureSection;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStep;

import java.util.List;

/**
 * La section actuelle, en JSON, telle que la maquette la montre à l'IA pour la
 * réécrire ({@code secJSON}) : titre, type, puis les seuls champs de sa nature.
 */
final class ProcedureJson {

    private ProcedureJson() {
    }

    static String section(ProcedureSection s) {
        StringBuilder b = new StringBuilder();
        b.append("{\"titre\":");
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
                    ProcedureStep x = s.steps().get(i);
                    b.append("{\"activite\":");
                    str(b, x.activite());
                    b.append(",\"responsable\":");
                    str(b, x.responsable());
                    b.append(",\"type\":");
                    str(b, x.type().json());
                    b.append(",\"non\":").append(x.non());
                    b.append(",\"description\":");
                    str(b, x.description());
                    b.append(",\"entree\":");
                    str(b, x.entree());
                    b.append(",\"sortie\":");
                    str(b, x.sortie());
                    b.append(",\"enregistrement\":");
                    str(b, x.enregistrement());
                    b.append('}');
                }
                b.append(']');
            }
            case TURTLE -> {
                b.append(",\"entrees\":");
                strings(b, s.turtle().entrees());
                b.append(",\"sorties\":");
                strings(b, s.turtle().sorties());
                b.append(",\"ressources\":");
                strings(b, s.turtle().ressources());
                b.append(",\"methodes\":");
                strings(b, s.turtle().methodes());
                b.append(",\"competences\":");
                strings(b, s.turtle().competences());
            }
            default -> {
                // Les sections calculées ne se montrent pas à l'IA.
            }
        }
        return b.append('}').toString();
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

    private static void str(StringBuilder b, String v) {
        b.append('"');
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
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
