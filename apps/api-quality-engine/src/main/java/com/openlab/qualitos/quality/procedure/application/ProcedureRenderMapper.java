package com.openlab.qualitos.quality.procedure.application;

import com.openlab.qualitos.quality.procedure.domain.Procedure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLabel;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLanguage;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSection;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStatus;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStep;
import com.openlab.qualitos.quality.procedure.domain.Revision;
import com.openlab.qualitos.quality.procedure.domain.SectionType;
import com.openlab.qualitos.quality.procedure.domain.Signatory;
import com.openlab.qualitos.quality.procedure.domain.SignatoryStatus;

import java.text.Normalizer;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Ce que les exports reçoivent, tiré de la procédure comme la maquette le fait
 * ({@code blocks}, {@code sigRows}, {@code toText}, nom de fichier de {@code exp}).
 */
public final class ProcedureRenderMapper {

    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final DateTimeFormatter MOMENT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private ProcedureRenderMapper() {
    }

    public static RenderableProcedure renderable(Procedure p, ZoneId zone) {
        List<ProcedureSection> sections = p.sections();
        // Les indicateurs du diagramme tortue sont repris de la section des indicateurs (turtleSvg).
        List<String> indicateurs = sections.stream().filter(s -> s.id().equals("indicateurs")).findFirst()
                .map(s -> s.rows().stream().map(r -> r.isEmpty() ? "" : r.get(0)).toList()).orElse(List.of());
        List<RenderableProcedure.Section> out = new ArrayList<>();
        for (int i = 0; i < sections.size(); i++) {
            out.add(section(String.valueOf(i + 1), sections.get(i), p, indicateurs, zone));
        }
        ProcedureLanguage l = p.criteria().language();
        Signatory pilot = p.pilot();
        String pilote = ProcedureLabel.function(pilot.function(), l)
                + (pilot.displayName().isEmpty() ? "" : " — " + pilot.displayName());
        return new RenderableProcedure(p.organisation(), p.titre(), p.code(), p.version(),
                ProcedureLabel.status(p.status(), l),
                p.approved(), p.dateApplication(), pilote, p.criteria().redacteurText(),
                p.criteria().pilotFunctionText(), out, p.contentHash(), l);
    }

    private static RenderableProcedure.Section section(String number, ProcedureSection s, Procedure p,
                                                      List<String> indicateurs, ZoneId zone) {
        return switch (s.type()) {
            case TEXT -> new RenderableProcedure.Section(number, s.titre(), "TEXT", s.paras(), null, null, null,
                    null, null, null);
            case LIST -> new RenderableProcedure.Section(number, s.titre(), "LIST", null, s.items(), null, null,
                    null, null, null);
            case TABLE -> new RenderableProcedure.Section(number, s.titre(), "TABLE", null, null, s.cols(),
                    s.rows(), null, null, null);
            case STEPS -> new RenderableProcedure.Section(number, s.titre(), "STEPS", null, null, null, null,
                    s.declencheur(), s.steps().stream().map(ProcedureRenderMapper::step).toList(), null);
            case TURTLE -> new RenderableProcedure.Section(number, s.titre(), "TURTLE", null, null, null, null,
                    null, null, new RenderableProcedure.Turtle(s.turtle().entrees(), s.turtle().sorties(),
                    s.turtle().ressources(), s.turtle().methodes(), s.turtle().competences(), indicateurs));
            case ORG -> new RenderableProcedure.Section(number, s.titre(), "ORG", null, null, null, null,
                    null, null, null);
            case HIST -> new RenderableProcedure.Section(number, s.titre(), "TABLE", null, null,
                    histCols(p.criteria().language()),
                    histRows(p), null, null, null);
            case SIG -> new RenderableProcedure.Section(number, s.titre(), "TABLE", null, null,
                    sigCols(p.criteria().language()),
                    sigRows(p, zone), null, null, null);
        };
    }

    private static RenderableProcedure.Step step(ProcedureStep x) {
        return new RenderableProcedure.Step(x.activite(), x.responsable(), x.decision(), x.non(),
                x.description(), x.entree(), x.sortie(), x.enregistrement());
    }

    static List<String> histCols(ProcedureLanguage l) {
        return ProcedureLabel.all(l, ProcedureLabel.VERSION, ProcedureLabel.DATE, ProcedureLabel.NATURE,
                ProcedureLabel.AUTEUR);
    }

    static List<String> sigCols(ProcedureLanguage l) {
        return ProcedureLabel.all(l, ProcedureLabel.FONCTION, ProcedureLabel.NOM, ProcedureLabel.ETAT,
                ProcedureLabel.DATE_EMPREINTE);
    }

    static List<List<String>> histRows(Procedure p) {
        List<List<String>> rows = new ArrayList<>();
        for (Revision r : p.revisions()) {
            rows.add(List.of(r.version(), r.date() == null ? "" : DAY.format(r.date()), r.nature(), r.auteur()));
        }
        return rows;
    }

    /** Les lignes du tableau d'approbation, comme {@code sigRows} de la maquette. */
    static List<List<String>> sigRows(Procedure p, ZoneId zone) {
        ProcedureLanguage l = p.criteria().language();
        List<List<String>> rows = new ArrayList<>();
        for (Signatory s : p.signatories()) {
            String fn = (s.pilot() ? ProcedureLabel.PILOTE.in(l) + " · " : "") + ProcedureLabel.function(s.function(), l)
                    + (s.required() && !s.pilot() ? ProcedureLabel.OBLIGATOIRE.in(l)
                    : s.pilot() ? "" : ProcedureLabel.OPTIONNEL.in(l));
            String etat = s.status() == SignatoryStatus.SIGNED ? ProcedureLabel.SIGNE.in(l)
                    : s.status() == SignatoryStatus.REQUESTED ? ProcedureLabel.EN_ATTENTE.in(l)
                    : ProcedureLabel.NON_DEMANDE.in(l);
            String quand = s.status() == SignatoryStatus.SIGNED && s.signedAt() != null && s.hash() != null
                    ? MOMENT.format(s.signedAt().atZone(zone)) + " · "
                    + s.hash().substring(0, Math.min(12, s.hash().length()))
                    : "—";
            rows.add(List.of(fn, s.displayName().isEmpty() ? "—" : s.displayName(), etat, quand));
        }
        return rows;
    }

    /** Le texte brut du document ({@code toText} de la maquette), versé comme contenu de la version GED. */
    public static String text(Procedure p) {
        StringBuilder b = new StringBuilder(p.organisation() + " — "
                + ProcedureLabel.PROCEDURE.in(p.criteria().language()) + p.titre() + " (" + p.code()
                + ", V" + p.version() + ")");
        List<ProcedureSection> sections = p.sections();
        for (int i = 0; i < sections.size(); i++) {
            ProcedureSection s = sections.get(i);
            String h = "\n" + (i + 1) + ". " + s.titre().toUpperCase(Locale.FRENCH) + "\n";
            b.append('\n');
            if (s.type() == SectionType.TEXT) {
                b.append(h).append(String.join("\n\n", s.paras()));
            } else if (s.type() == SectionType.LIST) {
                b.append(h).append(String.join("\n", s.items().stream().map(x -> "- " + x).toList()));
            } else if (s.type() == SectionType.TABLE) {
                b.append(h).append(String.join("\n", s.rows().stream().map(r -> String.join(" | ", r)).toList()));
            } else if (s.type() == SectionType.STEPS) {
                List<String> lines = new ArrayList<>();
                for (int k = 0; k < s.steps().size(); k++) {
                    ProcedureStep x = s.steps().get(k);
                    lines.add((k + 1) + ". " + x.activite() + " (" + x.responsable() + ") : " + x.description());
                }
                b.append(h).append(String.join("\n", lines));
            }
        }
        return b.toString();
    }

    /** Le nom de fichier d'un export, comme la maquette : code, titre, version, « -brouillon » tant que non approuvé. */
    public static String filename(Procedure p, String extension) {
        String code = p.code().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        String titre = Normalizer.normalize(p.titre().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("[\\u0300-\\u036f]", "").replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (titre.length() > 45) {
            titre = titre.substring(0, 45);
        }
        return code + "-" + titre + "-v" + p.version() + (p.status() == ProcedureStatus.APPROUVE ? "" : "-brouillon")
                + "." + extension;
    }
}
