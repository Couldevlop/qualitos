package com.openlab.qualitos.quality.procedure.domain;

import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.Option;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les contrôles d'un brouillon rédigé par l'IA, appliqués après la lecture de la
 * réponse et avant la création de la procédure (ADR 0173). Des règles pures : aucune
 * régénération, aucun appel, rien d'inventé.
 *
 * <ul>
 *   <li><b>Références</b> : seules restent celles des référentiels autorisés
 *       ({@link ProcedureCriteria#allowedReferences()}), sous leur libellé exact ; les
 *       autres sont écartées et nommées dans une note.</li>
 *   <li><b>Décisions</b> : une décision doit poser une question (un « ? » dans son
 *       activité ou sa description) et renvoyer, en cas de « non », à une étape
 *       strictement antérieure. Sinon elle devient une action, retour 0, et une note dit
 *       quelle étape, ce qui a changé et pourquoi. Une décision dont la sortie ou la
 *       description cite une autre étape que son « non » reçoit une note, sans
 *       changement.</li>
 *   <li><b>Normes non autorisées</b> : un référentiel du catalogue fermé
 *       ({@link ProcedureCatalog#REFERENTIALS}) cité dans le texte sans être autorisé
 *       reçoit une note qui nomme les sections ; le texte n'est pas coupé.</li>
 *   <li><b>Indicateurs</b> : une note unique demande au relecteur de valider leurs
 *       formules.</li>
 * </ul>
 *
 * <p>Chaque note tient dans une cellule ({@link ProcedureText#CELL}) et les notes
 * dans la limite d'une liste ({@link ProcedureText#MAX_ITEMS}) : un contrôle ne doit
 * jamais faire échouer la création d'un brouillon que l'IA a mis des minutes à rédiger.
 */
public final class AiDraftReview {

    /** Ce qui distingue une note de contrôle d'une note rédigée par l'IA. */
    public static final String PREFIX = "Contrôle automatique : ";
    /** L'identifiant de la section des références, tel que la mise en sections le pose. */
    public static final String REFERENCES_ID = "references";
    /** L'identifiant de la section des indicateurs, tel que la mise en sections le pose. */
    public static final String INDICATORS_ID = "indicateurs";

    static final int QUOTE_MAX = 80;
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern STEP_CITED = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:[ée]tapes?|steps?|pasos?|etapas?|schritte?n?)\\s*(?:n\\s*[°o]\\s*)?(\\d{1,3})(?!\\p{N})",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern TOKENS = Pattern.compile("\\p{L}+|\\p{N}+");

    /** Les sections contrôlées et les notes, celles de l'IA d'abord. */
    public record Result(List<ProcedureSection> sections, List<String> notes) {
        public Result {
            sections = List.copyOf(sections);
            notes = List.copyOf(notes);
        }
    }

    private AiDraftReview() {
    }

    /**
     * Contrôle un brouillon rédigé par l'IA.
     *
     * @param criteria les critères de la demande (référentiels cochés)
     * @param titre    le titre rédigé
     * @param sections les sections, dans l'ordre de la mise en sections
     * @param aiNotes  les notes rédigées par l'IA
     */
    public static Result review(ProcedureCriteria criteria, String titre, List<ProcedureSection> sections,
                                List<String> aiNotes) {
        List<String> allowed = criteria.allowedReferences();
        List<String> control = new ArrayList<>();
        List<ProcedureSection> out = new ArrayList<>(sections.size());
        for (ProcedureSection s : sections) {
            if (REFERENCES_ID.equals(s.id()) && s.type() == SectionType.LIST) {
                out.add(references(s, allowed, control));
            } else if (s.type() == SectionType.STEPS) {
                out.add(steps(s, control));
            } else {
                out.add(s);
            }
        }
        control.addAll(unallowedNorms(titre, out, allowed));
        out.stream().filter(s -> INDICATORS_ID.equals(s.id()) && s.type() == SectionType.TABLE)
                .findFirst().flatMap(AiDraftReview::formulas).ifPresent(control::add);
        return new Result(out, merged(aiNotes == null ? List.of() : aiNotes, control));
    }

    // ---------- A : références ----------

    /** Les références autorisées sous leur libellé exact, sans doublon ; les autres écartées et nommées. */
    static ProcedureSection references(ProcedureSection s, List<String> allowed, List<String> control) {
        Map<String, String> byKey = new LinkedHashMap<>();
        allowed.forEach(a -> byKey.put(key(a), a));
        Set<String> kept = new LinkedHashSet<>();
        List<String> dropped = new ArrayList<>();
        for (String item : s.items()) {
            if (item.isBlank()) {
                continue;
            }
            String label = byKey.get(key(item));
            if (label != null) {
                kept.add(label);
            } else if (!dropped.contains(item)) {
                dropped.add(item);
            }
        }
        if (!dropped.isEmpty()) {
            control.add(bounded(PREFIX + "référence(s) écartée(s), hors des référentiels autorisés ("
                            + String.join(", ", allowed) + ") : " + quoted(dropped) + ".",
                    PREFIX + dropped.size() + " référence(s) écartée(s), hors des référentiels autorisés ("
                            + String.join(", ", allowed) + ")."));
        }
        return ProcedureSection.list(s.id(), s.titre(), List.copyOf(kept));
    }

    // ---------- C : décisions ----------

    /** Les étapes d'une description de processus, chaque décision contrôlée. */
    static ProcedureSection steps(ProcedureSection s, List<String> control) {
        List<ProcedureStep> out = new ArrayList<>(s.steps().size());
        for (int i = 0; i < s.steps().size(); i++) {
            out.add(decision(i + 1, s.steps().get(i), control));
        }
        return ProcedureSection.steps(s.id(), s.titre(), s.declencheur(), out);
    }

    /**
     * Une étape contrôlée. Une action passe telle quelle. Une décision sans question, ou
     * dont le « non » ne renvoie pas à une étape strictement antérieure, devient une
     * action (on n'invente pas d'étape de retour). Une décision qui reste peut citer une
     * autre étape que son « non » : noté, rien n'est changé.
     *
     * @param n le numéro de l'étape, à partir de 1
     */
    static ProcedureStep decision(int n, ProcedureStep step, List<String> control) {
        if (!step.decision()) {
            return step;
        }
        List<String> reasons = new ArrayList<>();
        if (!asksQuestion(step)) {
            reasons.add("ni son activité ni sa description ne posent de question (aucun « ? »)");
        }
        if (!returnsBackward(n, step.non())) {
            reasons.add(n == 1
                    ? "aucune étape ne la précède : son retour « non » (" + step.non()
                    + ") ne peut pas renvoyer à une étape antérieure"
                    : "son retour « non » (" + step.non() + ") ne renvoie pas à une étape antérieure (1 à "
                    + (n - 1) + ")");
        }
        if (!reasons.isEmpty()) {
            control.add(PREFIX + "l’étape " + n + " « " + quote(step.activite())
                    + " » était marquée décision ; elle devient une action, sans retour « non », car "
                    + String.join(", et ", reasons) + ".");
            return new ProcedureStep(step.activite(), step.responsable(), StepKind.ACTION, 0, step.description(),
                    step.entree(), step.sortie(), step.enregistrement());
        }
        List<String> mismatches = new ArrayList<>();
        citedOtherThan(step.sortie(), step.non()).ifPresent(c -> mismatches.add("sa sortie cite " + c));
        citedOtherThan(step.description(), step.non()).ifPresent(c -> mismatches.add("sa description cite " + c));
        if (!mismatches.isEmpty()) {
            String head = PREFIX + "l’étape " + n + " « " + quote(step.activite()) + " » renvoie à l’étape "
                    + step.non() + " en cas de « non », mais ";
            String tail = " : incohérence à vérifier, rien n’a été changé.";
            control.add(bounded(head + String.join(" et ", mismatches) + tail,
                    head + "sa sortie ou sa description cite d’autres étapes" + tail));
        }
        return step;
    }

    /** Une décision pose une question : un « ? » dans son activité ou sa description. */
    static boolean asksQuestion(ProcedureStep step) {
        return step.activite().contains("?") || step.description().contains("?");
    }

    /** Le « non » de l'étape {@code n} renvoie à une étape strictement antérieure : 1 ≤ non < n. */
    static boolean returnsBackward(int n, int non) {
        return non >= 1 && non < n;
    }

    /** Les étapes qu'un texte cite (« retour en étape 4 ») autres que {@code non}, sinon rien. */
    static java.util.Optional<String> citedOtherThan(String text, int non) {
        Set<Integer> cited = new TreeSet<>();
        Matcher m = STEP_CITED.matcher(text);
        while (m.find()) {
            int v = Integer.parseInt(m.group(1));
            if (v != non) {
                cited.add(v);
            }
        }
        if (cited.isEmpty()) {
            return java.util.Optional.empty();
        }
        List<String> parts = cited.stream().map(String::valueOf).toList();
        return java.util.Optional.of((cited.size() == 1 ? "l’étape " : "les étapes ") + String.join(", ", parts));
    }

    // ---------- B : normes non autorisées citées dans le texte ----------

    /**
     * Une note par référentiel du catalogue fermé cité sans être autorisé, avec les
     * sections où il apparaît. Seul le catalogue compte : aucun autre référentiel n'est
     * recherché.
     */
    static List<String> unallowedNorms(String titre, List<ProcedureSection> sections, List<String> allowed) {
        Set<String> allowedKeys = new LinkedHashSet<>();
        allowed.forEach(a -> allowedKeys.add(key(a)));
        List<String> notes = new ArrayList<>();
        for (Option ref : ProcedureCatalog.REFERENTIALS) {
            if (allowedKeys.contains(key(ref.label()))) {
                continue;
            }
            List<Pattern> patterns = patterns(ref.label());
            List<String> where = new ArrayList<>();
            if (cites(titre == null ? "" : titre, patterns)) {
                where.add("Titre");
            }
            for (ProcedureSection s : sections) {
                if (texts(s).stream().anyMatch(t -> cites(t, patterns)) && !where.contains(s.titre())) {
                    where.add(s.titre());
                }
            }
            if (!where.isEmpty()) {
                notes.add(bounded(PREFIX + ref.label() + " est cité alors qu’il n’est pas coché (section(s) "
                                + quoted(where) + ") : à vérifier par le relecteur, le texte n’a pas été modifié.",
                        PREFIX + ref.label() + " est cité dans " + where.size()
                                + " section(s) alors qu’il n’est pas coché : à vérifier par le relecteur, le texte "
                                + "n’a pas été modifié."));
            }
        }
        return notes;
    }

    /**
     * Les motifs d'un libellé du catalogue, un par code (« AS9100 / EN 9100 » en donne
     * deux) : casse et espaces libres (« AS 9100 », « as9100 »), un qualificatif après le
     * préfixe admis (« ISO/IEC 27001 »), aucun chiffre collé après un numéro (« ISO 9001 »
     * ne se trouve pas dans « ISO 90011 », mais bien dans « ISO 9001:2015 » ou « AS9100D »).
     */
    static List<Pattern> patterns(String label) {
        List<Pattern> out = new ArrayList<>();
        for (String code : label.split("/")) {
            List<String> tokens = new ArrayList<>();
            Matcher m = TOKENS.matcher(code.strip());
            while (m.find()) {
                tokens.add(m.group());
            }
            if (tokens.isEmpty()) {
                continue;
            }
            StringBuilder p = new StringBuilder("(?<![\\p{L}\\p{N}])");
            for (int i = 0; i < tokens.size(); i++) {
                String t = tokens.get(i);
                if (i > 0) {
                    p.append("[\\s\\u00A0\\u202F-]*");
                }
                p.append(Pattern.quote(t));
                if (i == 0 && tokens.size() > 1 && Character.isLetter(t.charAt(0))) {
                    p.append("(?:\\s*/\\s*\\p{L}+)?");
                }
            }
            String last = tokens.get(tokens.size() - 1);
            p.append(Character.isDigit(last.charAt(0)) ? "(?!\\p{N})" : "(?![\\p{L}\\p{N}])");
            out.add(Pattern.compile(p.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
        }
        return out;
    }

    private static boolean cites(String text, List<Pattern> patterns) {
        return patterns.stream().anyMatch(p -> p.matcher(text).find());
    }

    /** Tous les textes rédigés d'une section, quelle que soit sa nature. */
    static List<String> texts(ProcedureSection s) {
        List<String> out = new ArrayList<>();
        out.add(s.titre());
        out.addAll(s.paras());
        out.addAll(s.items());
        out.addAll(s.cols());
        s.rows().forEach(out::addAll);
        out.add(s.declencheur());
        for (ProcedureStep st : s.steps()) {
            out.addAll(List.of(st.activite(), st.responsable(), st.description(), st.entree(), st.sortie(),
                    st.enregistrement()));
        }
        Turtle t = s.turtle();
        if (t != null) {
            out.addAll(t.entrees());
            out.addAll(t.sorties());
            out.addAll(t.ressources());
            out.addAll(t.methodes());
            out.addAll(t.competences());
        }
        return out;
    }

    // ---------- D : formules des indicateurs ----------

    /** Une note unique qui nomme les indicateurs dont la formule est à valider ; rien sans indicateur. */
    static java.util.Optional<String> formulas(ProcedureSection indicators) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < indicators.rows().size(); i++) {
            String name = indicators.rows().get(i).isEmpty() ? "" : indicators.rows().get(i).get(0);
            names.add(name.isBlank() ? "indicateur " + (i + 1) : name);
        }
        if (names.isEmpty()) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(bounded(
                PREFIX + "formule à valider par le relecteur pour chaque indicateur, rédigée par l’IA sans "
                        + "vérification : " + quoted(names) + ".",
                PREFIX + "formule à valider par le relecteur pour chacun des " + names.size()
                        + " indicateurs, rédigés par l’IA sans vérification."));
    }

    // ---------- notes ----------

    /**
     * Les notes de l'IA puis celles des contrôles. Si l'ensemble dépassait la limite
     * d'une liste, les dernières notes de l'IA cèdent la place, et une note le dit : un
     * contrôle n'est jamais perdu, et rien n'est retiré sans le dire.
     */
    static List<String> merged(List<String> aiNotes, List<String> control) {
        List<String> out = new ArrayList<>();
        if (aiNotes.size() + control.size() <= ProcedureText.MAX_ITEMS) {
            out.addAll(aiNotes);
        } else {
            int room = ProcedureText.MAX_ITEMS - control.size() - 1;
            out.addAll(aiNotes.subList(0, room));
            out.add(PREFIX + (aiNotes.size() - room) + " note(s) de l’IA non reprise(s), au-delà de la limite de "
                    + ProcedureText.MAX_ITEMS + " notes.");
        }
        out.addAll(control);
        return out;
    }

    /** La note complète si elle tient dans une cellule, sinon sa forme courte. */
    private static String bounded(String full, String fallback) {
        return full.length() <= ProcedureText.CELL ? full : fallback;
    }

    private static String quoted(List<String> values) {
        List<String> q = new ArrayList<>(values.size());
        values.forEach(v -> q.add("« " + quote(v) + " »"));
        return String.join(", ", q);
    }

    /** Un texte cité dans une note, ramené à une ligne et borné. */
    static String quote(String value) {
        String v = SPACES.matcher(value == null ? "" : value).replaceAll(" ").strip();
        return v.length() <= QUOTE_MAX ? v : v.substring(0, QUOTE_MAX - 1) + "…";
    }

    /** Sans espaces de bord ni doubles, en minuscules, sans accents. */
    static String key(String raw) {
        String d = Normalizer.normalize(SPACES.matcher(raw).replaceAll(" ").strip(), Normalizer.Form.NFD);
        return MARKS.matcher(d).replaceAll("").toLowerCase(Locale.ROOT);
    }
}
