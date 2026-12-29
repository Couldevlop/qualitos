package com.openlab.qualitos.quality.standards.normimport.domain;

import java.text.Normalizer;
import java.util.Locale;

/**
 * La disposition du classeur : le modèle à télécharger l'écrit, le lecteur la retrouve.
 *
 * <p>Les longueurs sont au plus celles des colonnes en base : une valeur trop longue se
 * signale à la ligne fautive au lieu de remonter comme une erreur de base de données.
 */
public final class WorkbookLayout {

    public static final String IDENTITY_SHEET = "Norme";
    public static final String REQUIREMENTS_SHEET = "Exigences";
    /** Exigences au plus dans une norme. */
    public static final int MAX_REQUIREMENTS = 2_000;
    /** Caractères au plus dans tout le classeur : Excel peut répéter une même cellule sans la recopier. */
    public static final int MAX_TOTAL_TEXT = 1_000_000;

    /** Les lignes de la feuille « Norme » : libellé en première colonne, valeur en seconde. */
    public enum IdentityField {
        CODE("Code", 100, true),
        NAME("Nom", 500, true),
        VERSION("Version", 30, true),
        PUBLISHER("Éditeur", 100, false);

        private final String label;
        private final int maxLength;
        private final boolean required;

        IdentityField(String label, int maxLength, boolean required) {
            this.label = label;
            this.maxLength = maxLength;
            this.required = required;
        }

        public String label() {
            return label;
        }

        public int maxLength() {
            return maxLength;
        }

        public boolean required() {
            return required;
        }
    }

    /** Les colonnes de la feuille « Exigences », dans l'ordre du modèle. */
    public enum Column {
        SECTION_CODE("Section", 20),
        SECTION_TITLE("Titre de la section", 500),
        CLAUSE_CODE("Clause", 30),
        CLAUSE_TITLE("Titre de la clause", 500),
        REQUIREMENT_CODE("Exigence", 30),
        REQUIREMENT_TEXT("Texte de l'exigence", 5_000),
        OBLIGATION("Obligation", 30),
        EVIDENCE("Preuve attendue", 2_000),
        RISK("Risque si absente", 30);

        private final String label;
        private final int maxLength;

        Column(String label, int maxLength) {
            this.label = label;
            this.maxLength = maxLength;
        }

        public String label() {
            return label;
        }

        public int maxLength() {
            return maxLength;
        }
    }

    /** Aucun libellé attendu n'en approche : au-delà, ce n'en est pas un, et on ne l'examine pas. */
    private static final int MAX_LABEL = 100;

    private WorkbookLayout() {
    }

    /** Un libellé se compare sans accent, sans casse ni ponctuation finale. */
    public static String normalize(String label) {
        if (label.length() > MAX_LABEL) {
            return "";
        }
        String plain = Normalizer.normalize(label, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('\u2019', '\'')
                .replace('\u00a0', ' ')
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");
        int end = plain.length();
        while (end > 0 && " :*".indexOf(plain.charAt(end - 1)) >= 0) {
            end--;
        }
        return plain.substring(0, end).strip();
    }
}
