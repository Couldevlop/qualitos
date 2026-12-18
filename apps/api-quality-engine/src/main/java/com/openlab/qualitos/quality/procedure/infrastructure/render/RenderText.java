package com.openlab.qualitos.quality.procedure.infrastructure.render;

import org.apache.pdfbox.pdmodel.font.PDFont;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/** Ce qui touche au texte des exports : césure, nettoyage selon le format visé. */
final class RenderText {

    /** Ce que savent écrire les polices standard du PDF (WinAnsiEncoding). */
    private static final BitSet ENCODABLE = encodable();

    private RenderText() {
    }

    static String nz(String s) {
        return s == null ? "" : s;
    }

    static <T> List<T> list(List<T> l) {
        return l == null ? List.of() : l;
    }

    /**
     * Ramène un texte à ce que les polices standard savent encoder, comme le rapport
     * 8D : tout le français passe (accents, guillemets, tirets, points de suspension,
     * puce) ; la flèche devient « -> » ; le reste devient « ? ». Perdre un signe vaut
     * mieux que perdre le document, PDFBox refusant un caractère qu'il ne sait pas écrire.
     */
    static String forPdf(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\n' || ch == '\r' || ch == '\t') {
                b.append(' ');
            } else if (ch == '\u2192') {
                b.append("->");
            } else {
                b.append(ENCODABLE.get(ch) ? ch : '?');
            }
        }
        return b.toString();
    }

    /** XML 1.0 refuse les caractères de commande : Word n'ouvrirait pas le fichier. */
    static String forXml(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\t' || ch == '\n' || ch == '\r' || (ch >= 0x20 && ch < 0xD800) || (ch >= 0xE000 && ch <= 0xFFFD)) {
                b.append(ch);
            } else if (Character.isHighSurrogate(ch) && i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) {
                b.append(ch).append(s.charAt(++i));
            } else {
                b.append(' ');
            }
        }
        return b.toString();
    }

    /**
     * Césure au nombre de caractères, celle des schémas de la maquette : au plus
     * {@code max} lignes de {@code n} caractères, la dernière tronquée d'un « … ».
     */
    static List<String> wrap(String s, int n, int max) {
        String t = nz(s).trim();
        List<String> lines = new ArrayList<>();
        String c = "";
        if (!t.isEmpty()) {
            for (String x : t.split("\\s+")) {
                if ((c + " " + x).trim().length() > n && !c.isEmpty()) {
                    lines.add(c);
                    c = x;
                } else {
                    c = (c + " " + x).trim();
                }
            }
        }
        if (!c.isEmpty()) {
            lines.add(c);
        }
        if (lines.size() > max) {
            List<String> cut = new ArrayList<>(lines.subList(0, max));
            String last = cut.get(max - 1);
            cut.set(max - 1, last.substring(0, Math.max(0, last.length() - 2)) + "\u2026");
            return cut;
        }
        return lines.isEmpty() ? List.of("") : lines;
    }

    /** Césure à la largeur, pour le corps du PDF ; un mot trop long est coupé au caractère. */
    static List<String> wrapWidth(String text, PDFont font, float size, float max) throws IOException {
        List<String> out = new ArrayList<>();
        String line = "";
        for (String word : nz(text).trim().split(" +")) {
            if (word.isEmpty()) {
                continue;
            }
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (width(font, size, candidate) <= max) {
                line = candidate;
                continue;
            }
            if (!line.isEmpty()) {
                out.add(line);
            }
            String rest = word;
            while (rest.length() > 1 && width(font, size, rest) > max) {
                int cut = rest.length() - 1;
                while (cut > 1 && width(font, size, rest.substring(0, cut)) > max) {
                    cut--;
                }
                out.add(rest.substring(0, cut));
                rest = rest.substring(cut);
            }
            line = rest;
        }
        if (!line.isEmpty() || out.isEmpty()) {
            out.add(line);
        }
        return out;
    }

    static float width(PDFont font, float size, String s) throws IOException {
        return font.getStringWidth(s) / 1000f * size;
    }

    private static BitSet encodable() {
        CharsetEncoder winAnsi = Charset.forName("windows-1252").newEncoder();
        BitSet set = new BitSet(Character.MAX_VALUE + 1);
        for (int c = ' '; c <= Character.MAX_VALUE; c++) {
            if (c != 0x7F && winAnsi.canEncode((char) c)) {
                set.set(c);
            }
        }
        return set;
    }
}
