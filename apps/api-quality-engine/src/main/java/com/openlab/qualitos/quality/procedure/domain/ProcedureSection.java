package com.openlab.qualitos.quality.procedure.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Une section du document. Seuls les champs de sa nature sont tenus ; les autres
 * restent vides — comme la normalisation de la maquette, qui ne garde d'une section
 * que ce que son type affiche.
 *
 * <p>Les lignes d'un tableau ont exactement autant de cellules que de colonnes :
 * complétées à vide ou coupées. Une ligne de travers décalerait sinon chaque
 * cellule d'une colonne, à l'écran comme dans l'export.
 */
public record ProcedureSection(String id, String titre, SectionType type,
                               List<String> paras, List<String> items,
                               List<String> cols, List<List<String>> rows,
                               String declencheur, List<ProcedureStep> steps, Turtle turtle) {

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{1,40}");
    public static final int MAX_COLS = 12;
    public static final int MAX_STEPS = 40;

    public ProcedureSection {
        if (id == null || !ID.matcher(id).matches()) {
            throw new ProcedureValidationException("Identifiant de section invalide.");
        }
        if (type == null) {
            throw new ProcedureValidationException("Type de section manquant.");
        }
        titre = ProcedureText.clean(titre, ProcedureText.TITLE, "titre de section");
        if (titre.isEmpty()) {
            titre = "Section";
        }
        paras = type == SectionType.TEXT
                ? ProcedureText.cleanAll(paras, ProcedureText.PARAGRAPH, "paragraphe") : List.of();
        items = type == SectionType.LIST
                ? ProcedureText.cleanAll(items, ProcedureText.CELL, "élément de liste") : List.of();
        if (type == SectionType.TABLE) {
            cols = ProcedureText.cleanAll(cols, ProcedureText.CELL, "colonne");
            if (cols.size() > MAX_COLS) {
                throw new ProcedureValidationException("Trop de colonnes (" + MAX_COLS + " au plus).");
            }
            rows = padRows(cols.size(), rows);
        } else {
            cols = List.of();
            rows = List.of();
        }
        if (type == SectionType.STEPS) {
            declencheur = ProcedureText.clean(declencheur, ProcedureText.CELL, "déclencheur");
            if (steps != null && steps.size() > MAX_STEPS) {
                throw new ProcedureValidationException("Trop d'étapes (" + MAX_STEPS + " au plus).");
            }
            steps = steps == null ? List.of() : List.copyOf(steps);
        } else {
            declencheur = "";
            steps = List.of();
        }
        turtle = type == SectionType.TURTLE ? (turtle == null ? Turtle.empty() : turtle) : null;
    }

    private static List<List<String>> padRows(int width, List<List<String>> rows) {
        if (rows == null) {
            return List.of();
        }
        if (rows.size() > ProcedureText.MAX_ITEMS) {
            throw new ProcedureValidationException(
                    "Trop de lignes (" + ProcedureText.MAX_ITEMS + " au plus).");
        }
        List<List<String>> out = new ArrayList<>(rows.size());
        for (List<String> r : rows) {
            List<String> cells = new ArrayList<>(width);
            for (int i = 0; i < width; i++) {
                String v = r != null && i < r.size() ? r.get(i) : "";
                cells.add(ProcedureText.clean(v, ProcedureText.CELL, "cellule"));
            }
            out.add(List.copyOf(cells));
        }
        return List.copyOf(out);
    }

    public static ProcedureSection text(String id, String titre, List<String> paras) {
        return new ProcedureSection(id, titre, SectionType.TEXT, paras, null, null, null, null, null, null);
    }

    public static ProcedureSection list(String id, String titre, List<String> items) {
        return new ProcedureSection(id, titre, SectionType.LIST, null, items, null, null, null, null, null);
    }

    public static ProcedureSection table(String id, String titre, List<String> cols, List<List<String>> rows) {
        return new ProcedureSection(id, titre, SectionType.TABLE, null, null, cols, rows, null, null, null);
    }

    public static ProcedureSection steps(String id, String titre, String declencheur, List<ProcedureStep> steps) {
        return new ProcedureSection(id, titre, SectionType.STEPS, null, null, null, null, declencheur, steps, null);
    }

    public static ProcedureSection turtle(String id, String titre, Turtle turtle) {
        return new ProcedureSection(id, titre, SectionType.TURTLE, null, null, null, null, null, null, turtle);
    }

    /** L'organigramme, l'historique, l'approbation : des sections sans contenu propre. */
    public static ProcedureSection computed(String id, String titre, SectionType type) {
        if (type != SectionType.ORG && type != SectionType.HIST && type != SectionType.SIG) {
            throw new ProcedureValidationException("Section calculée attendue.");
        }
        return new ProcedureSection(id, titre, type, null, null, null, null, null, null, null);
    }

    /** La même section sous un autre identifiant ; sa nature ne change pas. */
    public ProcedureSection withId(String newId) {
        return new ProcedureSection(newId, titre, type, paras, items, cols, rows, declencheur, steps, turtle);
    }
}
