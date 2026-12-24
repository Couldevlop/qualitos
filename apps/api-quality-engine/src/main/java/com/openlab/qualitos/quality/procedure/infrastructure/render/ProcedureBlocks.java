package com.openlab.qualitos.quality.procedure.infrastructure.render;

import com.openlab.qualitos.quality.procedure.application.RenderableProcedure;
import com.openlab.qualitos.quality.procedure.application.RenderableProcedure.Section;
import com.openlab.qualitos.quality.procedure.application.RenderableProcedure.Step;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLabel;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLanguage;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static com.openlab.qualitos.quality.procedure.infrastructure.render.RenderText.list;
import static com.openlab.qualitos.quality.procedure.infrastructure.render.RenderText.nz;

/**
 * La suite de blocs d'un export, commune au PDF et au Word : titre, cartouche,
 * sections numérotées, empreinte. C'est l'ordre et le contenu de l'export de la
 * maquette ; chaque format ne décide que de la mise en forme.
 */
final class ProcedureBlocks {

    sealed interface Block permits Title, Heading, SubHeading, Para, Bullets, Table, Diagram {
    }

    record Title(String text) implements Block {
    }

    record Heading(String text) implements Block {
    }

    record SubHeading(String text) implements Block {
    }

    /** Un paragraphe ; {@code small} pour la ligne d'empreinte, en petit et en gris. */
    record Para(String text, boolean small) implements Block {
    }

    record Bullets(List<String> items) implements Block {
    }

    record Table(List<String> cols, List<List<String>> rows) implements Block {
    }

    record Diagram(Drawing drawing) implements Block {
    }

    /** Les colonnes de gravité et de probabilité, dans chaque langue de rédaction. */
    private static final Pattern GRAVITY = Pattern.compile("^(Gravit|Graved|Severity|Schweregrad)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PROBABILITY = Pattern.compile("^(Probab|Wahrscheinlich)", Pattern.CASE_INSENSITIVE);

    private ProcedureBlocks() {
    }

    static List<String> headerCols(ProcedureLanguage l) {
        return ProcedureLabel.all(l, ProcedureLabel.ORGANISATION, ProcedureLabel.CODE, ProcedureLabel.VERSION,
                ProcedureLabel.STATUT, ProcedureLabel.APPLICATION, ProcedureLabel.PILOTE, ProcedureLabel.REDACTEUR);
    }

    static List<String> stepCols(ProcedureLanguage l) {
        return ProcedureLabel.all(l, ProcedureLabel.NUMERO, ProcedureLabel.ACTIVITE, ProcedureLabel.RESPONSABLE,
                ProcedureLabel.ENTREE, ProcedureLabel.SORTIE, ProcedureLabel.ENREGISTREMENT);
    }

    static List<Block> of(RenderableProcedure p) {
        ProcedureLanguage l = p.language();
        List<Block> b = new ArrayList<>();
        b.add(new Title(ProcedureLabel.PROCEDURE.in(l) + nz(p.titre())));
        b.add(new Table(headerCols(l), List.of(List.of(nz(p.organisation()), nz(p.code()), nz(p.version()),
                nz(p.statusLabel()), nz(p.dateApplication()), nz(p.pilote()),
                nz(p.redacteur()).isEmpty() ? "\u2014" : p.redacteur()))));
        for (Section s : list(p.sections())) {
            if (s == null) {
                continue;
            }
            b.add(new Heading(nz(s.number()) + ". " + nz(s.titre())));
            switch (nz(s.kind())) {
                case "TEXT" -> list(s.paras()).forEach(x -> b.add(new Para(nz(x), false)));
                case "LIST" -> b.add(new Bullets(list(s.items())));
                case "TABLE" -> b.add(view(list(s.cols()), list(s.rows()), l));
                case "ORG" -> addDiagram(b, ProcedureDiagrams.org(p));
                case "TURTLE" -> addDiagram(b, ProcedureDiagrams.turtle(p));
                case "STEPS" -> steps(b, p, s);
                default -> {
                    // Un genre inconnu n'a pas de corps : son titre seul reste dans le document.
                }
            }
        }
        b.add(new Para(ProcedureLabel.EMPREINTE.in(l) + nz(p.contentHash()), true));
        return b;
    }

    private static void steps(List<Block> b, RenderableProcedure p, Section s) {
        List<Step> steps = list(s.steps());
        if (!nz(s.declencheur()).isEmpty()) {
            b.add(new Para(ProcedureLabel.DECLENCHEUR_LIGNE.in(p.language()) + s.declencheur(), false));
        }
        if (!steps.isEmpty()) {
            addDiagram(b, ProcedureDiagrams.flow(p));
        }
        List<List<String>> rows = new ArrayList<>();
        for (int k = 0; k < steps.size(); k++) {
            Step x = steps.get(k);
            rows.add(List.of(String.valueOf(k + 1), nz(x.activite()), nz(x.responsable()), nz(x.entree()),
                    nz(x.sortie()), nz(x.enregistrement())));
        }
        b.add(new Table(stepCols(p.language()), rows));
        for (int k = 0; k < steps.size(); k++) {
            Step x = steps.get(k);
            b.add(new SubHeading(nz(s.number()) + "." + (k + 1) + " " + nz(x.activite()) + " \u2014 "
                    + nz(x.responsable())));
            b.add(new Para(nz(x.description()), false));
        }
    }

    private static void addDiagram(List<Block> b, Drawing d) {
        if (d != null) {
            b.add(new Diagram(d));
        }
    }

    /**
     * Le tableau tel qu'il s'affiche : chaque ligne à la largeur des colonnes, et une
     * colonne « Criticité » (gravité × probabilité) insérée quand les deux existent.
     * Une valeur absente, nulle ou non numérique compte pour 1, comme à l'écran.
     */
    static Table view(List<String> cols, List<List<String>> rows, ProcedureLanguage l) {
        List<String> c = new ArrayList<>();
        for (String col : cols) {
            c.add(nz(col));
        }
        List<List<String>> r = new ArrayList<>();
        for (List<String> row : rows) {
            List<String> padded = new ArrayList<>();
            for (int i = 0; i < cols.size(); i++) {
                padded.add(row != null && i < row.size() ? nz(row.get(i)) : "");
            }
            r.add(padded);
        }
        int g = indexOf(c, GRAVITY);
        int pr = indexOf(c, PROBABILITY);
        if (g > -1 && pr > -1) {
            int ci = Math.max(g, pr) + 1;
            c.add(ci, ProcedureLabel.CRITICITE.in(l));
            for (List<String> row : r) {
                row.add(ci, format(number(row.get(g)) * number(row.get(pr))));
            }
        }
        return new Table(c, r);
    }

    private static int indexOf(List<String> cols, Pattern p) {
        for (int i = 0; i < cols.size(); i++) {
            if (p.matcher(cols.get(i)).find()) {
                return i;
            }
        }
        return -1;
    }

    private static double number(String s) {
        try {
            double v = Double.parseDouble(nz(s).trim());
            return Double.isNaN(v) || v == 0 ? 1 : v;
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private static String format(double v) {
        return v == Math.rint(v) && !Double.isInfinite(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
