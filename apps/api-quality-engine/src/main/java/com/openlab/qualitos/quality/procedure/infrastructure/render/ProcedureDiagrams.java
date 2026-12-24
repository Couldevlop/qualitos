package com.openlab.qualitos.quality.procedure.infrastructure.render;

import com.openlab.qualitos.quality.procedure.application.RenderableProcedure;
import com.openlab.qualitos.quality.procedure.application.RenderableProcedure.Section;
import com.openlab.qualitos.quality.procedure.application.RenderableProcedure.Step;
import com.openlab.qualitos.quality.procedure.application.RenderableProcedure.Turtle;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLabel;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLanguage;
import com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.Box;
import com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.Poly;
import com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.Rgb;
import com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.Text;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import static com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.INK;
import static com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.WHITE;
import static com.openlab.qualitos.quality.procedure.infrastructure.render.Drawing.pt;
import static com.openlab.qualitos.quality.procedure.infrastructure.render.RenderText.list;
import static com.openlab.qualitos.quality.procedure.infrastructure.render.RenderText.nz;
import static com.openlab.qualitos.quality.procedure.infrastructure.render.RenderText.wrap;

/**
 * Les trois schémas de la procédure — logigramme en couloirs, organigramme
 * fonctionnel, diagramme tortue — avec la géométrie de la maquette : mêmes
 * dimensions, mêmes couleurs, même césure, pour que l'export ressemble à l'écran.
 */
final class ProcedureDiagrams {

    static final Rgb NAVY = Rgb.hex("#0E2A4D");
    static final Rgb BLUE = Rgb.hex("#1B5FB8");
    static final Rgb SOFT = Rgb.hex("#E7EEF8");
    static final Rgb OSOFT = Rgb.hex("#FDF0E0");
    static final Rgb ORANGE = Rgb.hex("#F08A1C");
    static final Rgb GREEN = Rgb.hex("#13805B");
    static final Rgb RED = Rgb.hex("#C0392B");
    static final Rgb LANE = Rgb.hex("#F5F7FA");
    static final Rgb LANE_RULE = Rgb.hex("#DBE1E9");
    static final Rgb PILOT = Rgb.hex("#F5A041");
    static final Rgb BROWN = Rgb.hex("#B45F06");

    /** Au-delà, un couloir de plus rendrait le logigramme illisible : la maquette s'arrête à sept. */
    static final int MAX_LANES = 7;
    static final int MAX_CHILDREN = 8;

    private static final double LW = 180;
    private static final double HH = 42;
    private static final double RH = 100;

    private ProcedureDiagrams() {
    }

    static Section section(RenderableProcedure p, String kind) {
        for (Section s : list(p.sections())) {
            if (s != null && kind.equals(s.kind())) {
                return s;
            }
        }
        return null;
    }

    private record Node(double x, double y, double w, double h, char kind, List<String> lines, int non) {
    }

    /** Le logigramme en couloirs ; {@code null} quand la procédure n'a pas d'étape. */
    static Drawing flow(RenderableProcedure p) {
        Section e = section(p, "STEPS");
        List<Step> st = e == null ? List.of() : list(e.steps());
        if (st.isEmpty()) {
            return null;
        }
        List<String> rs = new ArrayList<>();
        for (Step s : st) {
            rs.add(nz(s.responsable()).isEmpty() ? "\u2014" : s.responsable());
        }
        List<String> lanes = new ArrayList<>(new LinkedHashSet<>(rs));
        if (lanes.size() > MAX_LANES) {
            lanes = new ArrayList<>(lanes.subList(0, MAX_LANES));
        }
        int n = st.size();
        double w = lanes.size() * LW + 50;
        double h = HH + (n + 2) * RH;
        List<Node> nodes = new ArrayList<>();
        String decl = nz(e.declencheur()).isEmpty() ? ProcedureLabel.DECLENCHEUR.in(p.language()) : e.declencheur();
        nodes.add(new Node(cx(lane(lanes, rs.get(0))), cy(0), 130, 34, 'e', wrap(decl, 20, 2), 0));
        for (int i = 0; i < n; i++) {
            Step s = st.get(i);
            boolean d = s.decision();
            nodes.add(new Node(cx(lane(lanes, rs.get(i))), cy(i + 1), d ? 156 : 148, d ? 78 : 54, d ? 'd' : 'a',
                    wrap((i + 1) + ". " + nz(s.activite()), d ? 17 : 21, 3), s.non()));
        }
        nodes.add(new Node(cx(lane(lanes, rs.get(n - 1))), cy(n + 1), 130, 34, 'e',
                wrap(endLabel(section(p, "TURTLE"), p.language()), 20, 2), 0));

        Drawing dr = new Drawing(w, h);
        for (int i = 0; i < lanes.size(); i++) {
            dr.add(new Box(i * LW, 0, LW, h, 0, false, i % 2 == 1 ? WHITE : LANE, LANE_RULE, 1));
            dr.add(new Box(i * LW, 0, LW, HH, 0, false, NAVY, null, 0));
            dr.label(wrap(lanes.get(i), 24, 2), i * LW + LW / 2, HH / 2, 11, WHITE, true);
        }
        for (int i = 0; i < nodes.size() - 1; i++) {
            Node a = nodes.get(i);
            Node b = nodes.get(i + 1);
            double y1 = a.y() + a.h() / 2;
            double y2 = b.y() - b.h() / 2;
            if (a.x() == b.x()) {
                dr.arrow(pt(a.x(), y1), pt(b.x(), y2));
            } else {
                double mid = (y1 + y2) / 2;
                dr.arrow(pt(a.x(), y1), pt(a.x(), mid), pt(b.x(), mid), pt(b.x(), y2));
            }
            if (a.kind() == 'd') {
                dr.label(List.of(ProcedureLabel.OUI.in(p.language())), a.x() + 16, y1 + 11, 10, GREEN, true);
            }
        }
        int loops = 0;
        for (int i = 0; i < nodes.size(); i++) {
            Node a = nodes.get(i);
            if (a.kind() != 'd') {
                continue;
            }
            int t = a.non();
            if (!(t >= 1 && t <= n) || t == i) {
                t = Math.max(1, i - 1);
            }
            Node b = nodes.get(t);
            double lx = w - 14 - 8 * loops++;
            dr.arrow(pt(a.x() + a.w() / 2, a.y()), pt(lx, a.y()), pt(lx, b.y()), pt(b.x() + b.w() / 2, b.y()));
            dr.label(List.of(ProcedureLabel.NON.in(p.language())), a.x() + a.w() / 2 + 16, a.y() - 7, 10, RED, true);
        }
        for (Node a : nodes) {
            double x0 = a.x() - a.w() / 2;
            double y0 = a.y() - a.h() / 2;
            if (a.kind() == 'e') {
                dr.add(new Box(x0, y0, a.w(), a.h(), 17, false, NAVY, null, 0));
                dr.label(a.lines(), a.x(), a.y(), 10, WHITE, true);
            } else if (a.kind() == 'a') {
                dr.add(new Box(x0, y0, a.w(), a.h(), 6, false, SOFT, BLUE, 1.5));
                dr.label(a.lines(), a.x(), a.y(), 10.5, INK, false);
            } else {
                dr.add(new Poly(List.of(pt(a.x(), y0), pt(a.x() + a.w() / 2, a.y()), pt(a.x(), y0 + a.h()),
                        pt(x0, a.y())), true, OSOFT, ORANGE, 1.5, false));
                dr.label(a.lines(), a.x(), a.y(), 10, INK, false);
            }
        }
        return dr;
    }

    /** L'organigramme fonctionnel : le pilote, puis les fonctions citées dans les étapes. */
    static Drawing org(RenderableProcedure p) {
        Section e = section(p, "STEPS");
        String pilot = nz(p.pilotFunction());
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (Step s : e == null ? List.<Step>of() : list(e.steps())) {
            String r = nz(s.responsable());
            if (!r.isEmpty() && !r.equals(pilot)) {
                unique.add(r);
            }
        }
        List<String> kids = new ArrayList<>(unique);
        if (kids.size() > MAX_CHILDREN) {
            kids = kids.subList(0, MAX_CHILDREN);
        }
        double bw = 150;
        double g = 20;
        double w = Math.max(kids.size(), 2) * (bw + g) + g;
        double rx = w / 2;
        Drawing dr = new Drawing(w, 230);
        dr.add(new Box(rx - 100, 20, 200, 58, 8, false, NAVY, null, 0));
        dr.label(List.of(ProcedureLabel.PILOTE_PROCESSUS.in(p.language())), rx, 38, 10, PILOT, true);
        dr.label(wrap(pilot, 26, 2), rx, 60, 12, WHITE, true);
        if (!kids.isEmpty()) {
            dr.line(pt(rx, 78), pt(rx, 120));
            double first = g + bw / 2;
            double last = g + (kids.size() - 1) * (bw + g) + bw / 2;
            dr.line(pt(first, 120), pt(last, 120));
            for (int i = 0; i < kids.size(); i++) {
                double x = g + i * (bw + g) + bw / 2;
                dr.line(pt(x, 120), pt(x, 150));
                dr.add(new Box(x - bw / 2, 150, bw, 58, 8, false, SOFT, BLUE, 1.5));
                dr.label(wrap(kids.get(i), 22, 3), x, 179, 11, INK, true);
            }
        }
        return dr;
    }

    /** Le diagramme tortue ; {@code null} quand la procédure n'en a pas. */
    static Drawing turtle(RenderableProcedure p) {
        Section t = section(p, "TURTLE");
        if (t == null) {
            return null;
        }
        Turtle tu = t.turtle() == null ? new Turtle(null, null, null, null, null, null) : t.turtle();
        ProcedureLanguage l = p.language();
        Drawing dr = new Drawing(760, 470);
        box(dr, 10, 10, 240, 130, ProcedureLabel.RESSOURCES.in(l), tu.ressources(), BLUE);
        box(dr, 260, 10, 240, 130, ProcedureLabel.METHODES.in(l), tu.methodes(), BLUE);
        box(dr, 510, 10, 240, 130, ProcedureLabel.COMPETENCES.in(l), tu.competences(), BLUE);
        box(dr, 10, 160, 200, 150, ProcedureLabel.ENTREES.in(l), tu.entrees(), NAVY);
        box(dr, 550, 160, 200, 150, ProcedureLabel.SORTIES.in(l), tu.sorties(), NAVY);
        dr.add(new Box(250, 170, 260, 130, 60, false, OSOFT, ORANGE, 2));
        dr.label(List.of(ProcedureLabel.PROCESSUS.in(l)), 380, 205, 10, BROWN, true);
        dr.label(wrap(p.titre(), 26, 3), 380, 245, 13, NAVY, true);
        dr.arrow(pt(212, 235), pt(248, 235));
        dr.arrow(pt(512, 235), pt(548, 235));
        box(dr, 10, 330, 740, 130, ProcedureLabel.PILOTAGE.in(l), tu.indicateurs(), ORANGE);
        return dr;
    }

    private static void box(Drawing dr, double x, double y, double w, double h, String title,
                            List<String> items, Rgb col) {
        int max = Math.max(1, (int) Math.floor((h - 34) / 14));
        int ch = (int) Math.floor((w - 24) / 5.6);
        List<String> lines = new ArrayList<>();
        for (String item : list(items)) {
            List<String> wrapped = wrap(item, ch, 2);
            for (int k = 0; k < wrapped.size(); k++) {
                lines.add((k > 0 ? "  " : "\u2022 ") + wrapped.get(k));
            }
        }
        if (lines.size() > max) {
            lines = new ArrayList<>(lines.subList(0, max));
            String last = lines.get(max - 1);
            lines.set(max - 1, last.substring(0, Math.max(0, last.length() - 2)) + "\u2026");
        }
        dr.add(new Box(x, y, w, h, 8, false, WHITE, col, 1.5));
        dr.add(new Box(x, y, w, 26, 8, true, col, null, 0));
        dr.label(List.of(title), x + w / 2, y + 13, 11, WHITE, true);
        for (int i = 0; i < lines.size(); i++) {
            dr.add(new Text(lines.get(i), x + 12, y + 46 + i * 14, 10.5, INK, false, false));
        }
    }

    private static String endLabel(Section turtle, ProcedureLanguage l) {
        if (turtle != null && turtle.turtle() != null) {
            List<String> out = list(turtle.turtle().sorties());
            if (!out.isEmpty() && !nz(out.get(0)).isEmpty()) {
                return out.get(0);
            }
        }
        return ProcedureLabel.FIN.in(l);
    }

    private static int lane(List<String> lanes, String r) {
        int i = lanes.indexOf(r);
        return i < 0 ? lanes.size() - 1 : i;
    }

    private static double cx(int lane) {
        return lane * LW + LW / 2;
    }

    private static double cy(int row) {
        return HH + row * RH + RH / 2;
    }
}
