package com.openlab.qualitos.quality.procedure.domain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import static com.openlab.qualitos.quality.procedure.domain.AiDraftReview.PREFIX;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les contrôles d'un brouillon rédigé par l'IA (ADR 0173), en JUnit nu. */
class AiDraftReviewTest {

    private static final List<String> INDICATOR_COLS =
            List.of("Indicateur", "Formule", "Cible indicative", "Fréquence");

    // ---------- le cas PR-MAI-001 (préproduction, 2026-12-20) ----------

    /** Les critères de la génération : Maintenance › Maintenance préventive, Support, Standard, seul ISO 9001 coché. */
    private static ProcedureCriteria maintenance() {
        return ProcedureCriteria.fromCodes("ACME", null, "", "", "RESP_MAINTENANCE", "MAI", "MAI-1", "SUPPORT",
                "STANDARD", "TOUS", List.of("ISO_9001"), "", null);
    }

    private static ProcedureStep action(String activite, String description, String sortie) {
        return new ProcedureStep(activite, "Technicien de maintenance", StepKind.ACTION, 0, description, "",
                sortie, "");
    }

    private static ProcedureStep decision(String activite, int non, String description, String sortie) {
        return new ProcedureStep(activite, "Responsable maintenance", StepKind.DECISION, non, description, "",
                sortie, "");
    }

    /**
     * Le brouillon PR-MAI-001 reconstitué à partir des défauts relevés : 8 étapes, décisions
     * aux étapes 1, 5, 7 et 8 avec un « non » à 1, 1, 6 et 7 ; AS9100 et ISO 27001 cités
     * dans l'objet, le domaine et les références ; une formule de disponibilité fausse.
     */
    private static List<ProcedureSection> prMai001() {
        List<ProcedureStep> steps = List.of(
                decision("Validation du plan technique", 1,
                        "Le plan technique est-il validé par le responsable ? Il conditionne la suite.",
                        "Plan validé"),
                action("Planifier les interventions", "Les interventions sont planifiées.", "Planning"),
                action("Préparer les pièces et outils", "Les pièces sont préparées.", "Kit d’intervention"),
                action("Réaliser l’intervention", "L’intervention est réalisée selon la gamme.", "Rapport"),
                decision("Contrôle de conformité", 1, "L’équipement est-il conforme après intervention ?",
                        "Non conforme : retour en étape 4"),
                action("Clôturer l’intervention", "Le bon de travail est clôturé.", "Bon clôturé"),
                decision("Analyse post-intervention", 6, "Les écarts constatés sont analysés.", "Analyse"),
                decision("Revue du plan technique", 7, "Le plan est revu chaque année.", "Plan révisé"));
        List<ProcedureSection> s = new ArrayList<>();
        s.add(ProcedureSection.text("objet", "Objet", List.of(
                "Cette procédure définit la maintenance préventive selon l’ISO 9001, l’AS9100 et l’ISO 27001.")));
        s.add(ProcedureSection.text("domaine", "Domaine d’application", List.of(
                "Elle s’applique aux équipements critiques, conformément aux exigences AS9100 et ISO 27001.")));
        s.add(ProcedureSection.list("references", "Références", List.of("ISO 9001", "AS9100", "ISO 27001")));
        s.add(ProcedureSection.table("definitions", "Définitions et abréviations", List.of("Terme", "Définition"),
                List.of(List.of("MTBF", "Temps moyen entre pannes"))));
        s.add(ProcedureSection.computed("org", "Organigramme fonctionnel du processus", SectionType.ORG));
        s.add(ProcedureSection.turtle("tortue", "Diagramme tortue du processus", Turtle.empty()));
        s.add(ProcedureSection.steps("etapes", "Description du processus", "Échéance du plan", steps));
        s.add(ProcedureSection.table("indicateurs", "Indicateurs de performance", INDICATOR_COLS, List.of(
                List.of("Disponibilité des équipements",
                        "(Disponibilité / Nombre d’interventions annuelles) * 100", "≥ 95 %", "Mensuelle"),
                List.of("Taux de réalisation du plan", "Interventions réalisées / prévues", "≥ 90 %",
                        "Mensuelle"))));
        s.add(ProcedureSection.computed("hist", "Historique des révisions", SectionType.HIST));
        s.add(ProcedureSection.computed("sig", "Approbation", SectionType.SIG));
        return s;
    }

    @Test
    void the_pr_mai_001_draft_is_corrected_and_annotated() {
        AiDraftReview.Result r = AiDraftReview.review(maintenance(), "Maintenance préventive", prMai001(),
                List.of("Fréquences à confirmer"));

        ProcedureSection etapes = r.sections().stream().filter(x -> "etapes".equals(x.id())).findFirst()
                .orElseThrow();
        assertThat(etapes.steps()).extracting(ProcedureStep::type).containsExactly(StepKind.ACTION,
                StepKind.ACTION, StepKind.ACTION, StepKind.ACTION, StepKind.DECISION, StepKind.ACTION,
                StepKind.ACTION, StepKind.ACTION);
        assertThat(etapes.steps()).extracting(ProcedureStep::non).containsExactly(0, 0, 0, 0, 1, 0, 0, 0);
        // Rien d'autre n'a changé dans les étapes : ni activité, ni description, ni sortie.
        assertThat(etapes.steps()).extracting(ProcedureStep::activite).containsExactly(
                "Validation du plan technique", "Planifier les interventions", "Préparer les pièces et outils",
                "Réaliser l’intervention", "Contrôle de conformité", "Clôturer l’intervention",
                "Analyse post-intervention", "Revue du plan technique");
        assertThat(etapes.steps().get(4).sortie()).isEqualTo("Non conforme : retour en étape 4");

        ProcedureSection refs = r.sections().stream().filter(x -> "references".equals(x.id())).findFirst()
                .orElseThrow();
        assertThat(refs.items()).containsExactly("ISO 9001");
        // Le texte rédigé n'est pas coupé.
        assertThat(r.sections().get(0).paras().get(0)).contains("AS9100", "ISO 27001");

        assertThat(r.notes()).containsExactly(
                "Fréquences à confirmer",
                PREFIX + "référence(s) écartée(s), hors des référentiels autorisés (ISO 9001) : « AS9100 », "
                        + "« ISO 27001 ».",
                PREFIX + "l’étape 1 « Validation du plan technique » était marquée décision ; elle devient une "
                        + "action, sans retour « non », car aucune étape ne la précède : son retour « non » (1) ne "
                        + "peut pas renvoyer à une étape antérieure.",
                PREFIX + "l’étape 5 « Contrôle de conformité » renvoie à l’étape 1 en cas de « non », mais sa "
                        + "sortie cite l’étape 4 : incohérence à vérifier, rien n’a été changé.",
                PREFIX + "l’étape 7 « Analyse post-intervention » était marquée décision ; elle devient une "
                        + "action, sans retour « non », car ni son activité ni sa description ne posent de question "
                        + "(aucun « ? »).",
                PREFIX + "l’étape 8 « Revue du plan technique » était marquée décision ; elle devient une "
                        + "action, sans retour « non », car ni son activité ni sa description ne posent de question "
                        + "(aucun « ? »).",
                PREFIX + "AS9100 / EN 9100 est cité alors qu’il n’est pas coché (section(s) « Objet », « Domaine "
                        + "d’application ») : à vérifier par le relecteur, le texte n’a pas été modifié.",
                PREFIX + "ISO 27001 est cité alors qu’il n’est pas coché (section(s) « Objet », « Domaine "
                        + "d’application ») : à vérifier par le relecteur, le texte n’a pas été modifié.",
                PREFIX + "formule à valider par le relecteur pour chaque indicateur, rédigée par l’IA sans "
                        + "vérification : « Disponibilité des équipements », « Taux de réalisation du plan ».");

        // Le brouillon contrôlé se crée : notes et étapes dans les bornes de l'agrégat.
        Procedure p = Procedure.draft(UUID.randomUUID(), ProcedureSamples.TENANT, "PR-MAI-001",
                "Maintenance préventive", GenerationMode.AI, maintenance(), r.sections(), r.notes(), List.of(),
                ProcedureSamples.CREATOR, "Claire", ProcedureSamples.NOW, ProcedureSamples.TODAY);
        assertThat(p.notes()).hasSize(9);
    }

    // ---------- A : références ----------

    @Test
    void the_allowed_references_are_the_checked_labels_or_iso_9001() {
        assertThat(maintenance().allowedReferences()).containsExactly("ISO 9001");
        assertThat(ProcedureSamples.criteria().allowedReferences()).containsExactly("ISO 9001", "IATF 16949");
        ProcedureCriteria none = ProcedureCriteria.fromCodes("", null, "", "", "RESP_QUALITE", "QUA", "QUA-1",
                "SUPPORT", "STANDARD", "TOUS", List.of(), "", null);
        assertThat(none.allowedReferences()).containsExactly("ISO 9001");
    }

    @Test
    void references_keep_the_exact_label_once_and_drop_the_others_by_name() {
        List<String> control = new ArrayList<>();
        ProcedureSection s = AiDraftReview.references(ProcedureSection.list("references", "Références",
                        List.of("  iso   9001 ", "ISO 9001", "", "IATF 16949", "ISO 9001:2015", "ISO 9001:2015")),
                List.of("ISO 9001", "IATF 16949"), control);

        assertThat(s.items()).containsExactly("ISO 9001", "IATF 16949");
        assertThat(s.id()).isEqualTo("references");
        assertThat(control).containsExactly(PREFIX + "référence(s) écartée(s), hors des référentiels autorisés "
                + "(ISO 9001, IATF 16949) : « ISO 9001:2015 ».");
    }

    @Test
    void allowed_references_add_no_note() {
        List<String> control = new ArrayList<>();
        AiDraftReview.references(ProcedureSection.list("references", "Références", List.of("ISO 9001")),
                List.of("ISO 9001"), control);
        assertThat(control).isEmpty();
    }

    @Test
    void many_dropped_references_give_a_short_note_that_fits_a_cell() {
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            many.add("Règlement " + i + " " + "x".repeat(70));
        }
        List<String> control = new ArrayList<>();
        AiDraftReview.references(ProcedureSection.list("references", "Références", many), List.of("ISO 9001"),
                control);
        assertThat(control).containsExactly(PREFIX + "60 référence(s) écartée(s), hors des référentiels "
                + "autorisés (ISO 9001).");
    }

    // ---------- C : décisions ----------

    @Test
    void a_decision_returns_to_a_strictly_earlier_step() {
        assertThat(AiDraftReview.returnsBackward(3, 1)).isTrue();
        assertThat(AiDraftReview.returnsBackward(3, 2)).isTrue();
        assertThat(AiDraftReview.returnsBackward(3, 3)).isFalse();
        assertThat(AiDraftReview.returnsBackward(3, 4)).isFalse();
        assertThat(AiDraftReview.returnsBackward(3, 0)).isFalse();
        assertThat(AiDraftReview.returnsBackward(1, 1)).isFalse();
    }

    @Test
    void an_action_passes_unchanged() {
        List<String> control = new ArrayList<>();
        ProcedureStep a = action("Faire", "Retour en étape 9.", "");
        assertThat(AiDraftReview.decision(2, a, control)).isSameAs(a);
        assertThat(control).isEmpty();
    }

    @Test
    void a_valid_decision_stays_without_note() {
        List<String> control = new ArrayList<>();
        ProcedureStep d = decision("Le produit est-il conforme ?", 2, "On reprend à l’étape 2.", "Étape 2");
        assertThat(AiDraftReview.decision(3, d, control)).isSameAs(d);
        assertThat(control).isEmpty();
    }

    @Test
    void a_decision_whose_return_is_not_earlier_becomes_an_action() {
        List<String> control = new ArrayList<>();
        ProcedureStep out = AiDraftReview.decision(3, decision("Conforme ?", 5, "d", "s"), control);
        assertThat(out.type()).isEqualTo(StepKind.ACTION);
        assertThat(out.non()).isZero();
        assertThat(out.activite()).isEqualTo("Conforme ?");
        assertThat(control).containsExactly(PREFIX + "l’étape 3 « Conforme ? » était marquée décision ; elle "
                + "devient une action, sans retour « non », car son retour « non » (5) ne renvoie pas à une étape "
                + "antérieure (1 à 2).");
    }

    @Test
    void a_decision_without_return_becomes_an_action() {
        List<String> control = new ArrayList<>();
        assertThat(AiDraftReview.decision(4, decision("Conforme ?", 0, "d", "s"), control).decision()).isFalse();
        assertThat(control).singleElement().asString().contains("son retour « non » (0)", "(1 à 3)");
    }

    @Test
    void a_decision_failing_both_rules_says_both_reasons() {
        List<String> control = new ArrayList<>();
        AiDraftReview.decision(2, decision("Vérifier", 2, "On vérifie.", ""), control);
        assertThat(control).containsExactly(PREFIX + "l’étape 2 « Vérifier » était marquée décision ; elle "
                + "devient une action, sans retour « non », car ni son activité ni sa description ne posent de "
                + "question (aucun « ? »), et son retour « non » (2) ne renvoie pas à une étape antérieure (1 à 1).");
    }

    @Test
    void a_question_in_the_description_is_enough() {
        assertThat(AiDraftReview.asksQuestion(decision("Contrôle", 1, "Est-ce conforme ?", ""))).isTrue();
        assertThat(AiDraftReview.asksQuestion(decision("Conforme ?", 1, "", ""))).isTrue();
        assertThat(AiDraftReview.asksQuestion(decision("Contrôle", 1, "Contrôle.", ""))).isFalse();
    }

    @Test
    void a_decision_citing_other_steps_in_its_description_and_output_is_noted_unchanged() {
        List<String> control = new ArrayList<>();
        ProcedureStep d = decision("Conforme ?", 2, "Sinon, reprendre à l’Étape n° 3 puis à l’etape 1.",
                "Retour étapes 4");
        assertThat(AiDraftReview.decision(5, d, control)).isSameAs(d);
        assertThat(control).containsExactly(PREFIX + "l’étape 5 « Conforme ? » renvoie à l’étape 2 en cas de "
                + "« non », mais sa sortie cite l’étape 4 et sa description cite les étapes 1, 3 : incohérence à "
                + "vérifier, rien n’a été changé.");
    }

    @Test
    void a_decision_citing_too_many_steps_gives_a_short_note() {
        StringBuilder d = new StringBuilder("Conforme ?");
        for (int i = 100; i < 600; i++) {
            d.append(" étape ").append(i);
        }
        List<String> control = new ArrayList<>();
        AiDraftReview.decision(5, decision("Conforme ?", 2, d.toString(), ""), control);
        assertThat(control).containsExactly(PREFIX + "l’étape 5 « Conforme ? » renvoie à l’étape 2 en cas de "
                + "« non », mais sa sortie ou sa description cite d’autres étapes : incohérence à vérifier, rien "
                + "n’a été changé.");
    }

    @Test
    void cited_steps_ignore_other_numbers() {
        assertThat(AiDraftReview.citedOtherThan("Voir la fiche 4 et l’étape 2.", 2)).isEmpty();
        assertThat(AiDraftReview.citedOtherThan("étape 1234", 3)).isEmpty();
        assertThat(AiDraftReview.citedOtherThan("étape no 7", 3)).contains("l’étape 7");
    }

    @Test
    void steps_keep_their_section_and_trigger() {
        ProcedureSection s = ProcedureSection.steps("etapes", "Description", "Déclencheur",
                List.of(action("A", "", ""), decision("B", 1, "b", "")));
        List<String> control = new ArrayList<>();
        ProcedureSection out = AiDraftReview.steps(s, control);
        assertThat(out.id()).isEqualTo("etapes");
        assertThat(out.titre()).isEqualTo("Description");
        assertThat(out.declencheur()).isEqualTo("Déclencheur");
        assertThat(out.steps()).extracting(ProcedureStep::type).containsExactly(StepKind.ACTION, StepKind.ACTION);
        assertThat(control).hasSize(1);
    }

    @Test
    void a_long_activity_is_quoted_short_in_the_note() {
        List<String> control = new ArrayList<>();
        AiDraftReview.decision(1, decision("a".repeat(500), 1, "?", ""), control);
        assertThat(control.get(0)).contains("« " + "a".repeat(AiDraftReview.QUOTE_MAX - 1) + "… »");
        assertThat(AiDraftReview.quote(null)).isEmpty();
        assertThat(AiDraftReview.quote(" deux\n lignes ")).isEqualTo("deux lignes");
    }

    // ---------- B : normes non autorisées ----------

    private static boolean matches(String label, String text) {
        return AiDraftReview.patterns(label).stream().anyMatch(p -> p.matcher(text).find());
    }

    @Test
    void norm_codes_are_found_whatever_their_spacing_and_case() {
        assertThat(matches("AS9100 / EN 9100", "selon l’AS 9100")).isTrue();
        assertThat(matches("AS9100 / EN 9100", "selon as9100D")).isTrue();
        assertThat(matches("AS9100 / EN 9100", "NF EN9100")).isTrue();
        assertThat(matches("ISO 27001", "ISO/IEC 27001:2022")).isTrue();
        assertThat(matches("ISO 27001", "iso 27001")).isTrue();
        assertThat(matches("ISO 9001", "ISO 9001:2015")).isTrue();
        assertThat(matches("ISO 9001", "ISO\u00A09001")).isTrue();
        assertThat(matches("ISO 22000 / FSSC 22000", "certifié FSSC 22000")).isTrue();
        assertThat(matches("IFS Food", "référentiel IFS Food v8")).isTrue();
        assertThat(matches("Qualiopi", "certification QUALIOPI")).isTrue();

        assertThat(matches("ISO 9001", "ISO 90011")).isFalse();
        assertThat(matches("ISO 9001", "ISO 19001")).isFalse();
        assertThat(matches("ISO 9001", "XISO 9001")).isFalse();
        assertThat(matches("IFS Food", "IFS Foodie")).isFalse();
        assertThat(matches("Qualiopique", "Qualiopi")).isFalse();
        assertThat(matches("ISO 14001", "ISO 9001")).isFalse();
    }

    @Test
    void every_code_of_a_label_gives_a_pattern_and_empty_parts_none() {
        assertThat(AiDraftReview.patterns("AS9100 / EN 9100")).hasSize(2);
        assertThat(AiDraftReview.patterns("ISO 9001 / ")).extracting(Pattern::pattern).hasSize(1);
    }

    @Test
    void unallowed_norms_are_noted_with_every_section_where_they_appear() {
        List<ProcedureSection> s = List.of(
                ProcedureSection.text("a", "Objet", List.of("Rien.")),
                ProcedureSection.table("t", "Tableau", List.of("IATF 16949"), List.of(List.of("Qualiopi"))),
                ProcedureSection.turtle("tortue", "Tortue", new Turtle(List.of(), List.of(), List.of(),
                        List.of("ISO 13485"), List.of())),
                ProcedureSection.steps("etapes", "Étapes", "Audit ISO 45001", List.of(
                        new ProcedureStep("A", "R", StepKind.ACTION, 0, "", "", "", "Registre IFS Food"))),
                ProcedureSection.list("l", "Liste", List.of("ISO 14001")),
                ProcedureSection.list("l2", "Liste", List.of("ISO 14001 encore")));

        List<String> notes = AiDraftReview.unallowedNorms("Procédure ISO 22000", s, List.of("ISO 9001"));

        assertThat(notes).hasSize(7);
        assertThat(notes.get(0)).startsWith(PREFIX + "ISO 14001 est cité").contains("(section(s) « Liste »)");
        assertThat(notes).anySatisfy(n -> assertThat(n).startsWith(PREFIX + "ISO 22000 / FSSC 22000")
                .contains("« Titre »"));
        assertThat(notes).anySatisfy(n -> assertThat(n).startsWith(PREFIX + "IATF 16949").contains("« Tableau »"));
        assertThat(notes).anySatisfy(n -> assertThat(n).startsWith(PREFIX + "Qualiopi").contains("« Tableau »"));
        assertThat(notes).anySatisfy(n -> assertThat(n).startsWith(PREFIX + "ISO 13485").contains("« Tortue »"));
        assertThat(notes).anySatisfy(n -> assertThat(n).startsWith(PREFIX + "ISO 45001").contains("« Étapes »"));
        assertThat(notes).anySatisfy(n -> assertThat(n).startsWith(PREFIX + "IFS Food").contains("« Étapes »"));
    }

    @Test
    void allowed_norms_are_not_noted() {
        List<ProcedureSection> s = List.of(ProcedureSection.text("a", "Objet",
                List.of("Selon l’ISO 9001 et l’IATF 16949.")));
        assertThat(AiDraftReview.unallowedNorms(null, s, List.of("ISO 9001", "IATF 16949"))).isEmpty();
        // Sans référentiel coché, ISO 9001 est le référentiel admis : il n'est pas signalé.
        assertThat(AiDraftReview.unallowedNorms("", List.of(ProcedureSection.text("a", "Objet",
                List.of("Selon l’ISO 9001."))), List.of("ISO 9001"))).isEmpty();
    }

    @Test
    void a_norm_cited_in_too_many_sections_gives_a_short_note() {
        List<ProcedureSection> s = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            s.add(ProcedureSection.text("s" + i, i + " " + "t".repeat(80), List.of("ISO 27001")));
        }
        assertThat(AiDraftReview.unallowedNorms("", s, List.of("ISO 9001"))).containsExactly(PREFIX
                + "ISO 27001 est cité dans 40 section(s) alors qu’il n’est pas coché : à vérifier par le relecteur, "
                + "le texte n’a pas été modifié.");
    }

    // ---------- D : formules ----------

    @Test
    void formulas_are_listed_in_one_note_and_an_unnamed_indicator_by_its_rank() {
        ProcedureSection t = ProcedureSection.table("indicateurs", "Indicateurs", INDICATOR_COLS,
                List.of(List.of("MTBF", "f", "c", "m"), List.of("", "f", "c", "m")));
        assertThat(AiDraftReview.formulas(t)).contains(PREFIX + "formule à valider par le relecteur pour chaque "
                + "indicateur, rédigée par l’IA sans vérification : « MTBF », « indicateur 2 ».");
    }

    @Test
    void no_indicator_no_formula_note() {
        assertThat(AiDraftReview.formulas(ProcedureSection.table("indicateurs", "Indicateurs", INDICATOR_COLS,
                List.of()))).isEmpty();
        ProcedureSection noCols = ProcedureSection.table("indicateurs", "Indicateurs", List.of(),
                List.of(List.of()));
        assertThat(AiDraftReview.formulas(noCols)).contains(PREFIX + "formule à valider par le relecteur pour "
                + "chaque indicateur, rédigée par l’IA sans vérification : « indicateur 1 ».");
    }

    @Test
    void many_indicators_give_a_short_note() {
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            rows.add(List.of("Indicateur " + "i".repeat(70) + i, "f", "c", "m"));
        }
        assertThat(AiDraftReview.formulas(ProcedureSection.table("indicateurs", "Indicateurs", INDICATOR_COLS,
                rows))).contains(PREFIX + "formule à valider par le relecteur pour chacun des 50 indicateurs, "
                + "rédigés par l’IA sans vérification.");
    }

    // ---------- notes ----------

    @Test
    void control_notes_follow_the_ai_notes_and_never_exceed_the_list_limit() {
        List<String> ai = Collections.nCopies(ProcedureText.MAX_ITEMS, "n");
        List<String> merged = AiDraftReview.merged(ai, List.of("c1", "c2", "c3"));

        assertThat(merged).hasSize(ProcedureText.MAX_ITEMS);
        assertThat(merged.subList(0, 96)).containsOnly("n");
        assertThat(merged.get(96)).isEqualTo(PREFIX + "4 note(s) de l’IA non reprise(s), au-delà de la limite de "
                + "100 notes.");
        assertThat(merged.subList(97, 100)).containsExactly("c1", "c2", "c3");
        assertThat(AiDraftReview.merged(List.of("a"), List.of("c"))).containsExactly("a", "c");
    }

    @Test
    void a_review_without_ai_notes_references_or_indicators_adds_only_what_it_finds() {
        List<ProcedureSection> s = List.of(ProcedureSection.text("objet", "Objet", List.of("Texte.")),
                ProcedureSection.text("references", "Références", List.of("Pas une liste")),
                ProcedureSection.text("indicateurs", "Indicateurs", List.of("Pas un tableau")));
        AiDraftReview.Result r = AiDraftReview.review(maintenance(), null, s, null);
        assertThat(r.sections()).isEqualTo(s);
        assertThat(r.notes()).isEmpty();
        assertThatThrownBy(() -> r.notes().add("x")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void the_text_key_ignores_case_accents_and_spaces() {
        assertThat(AiDraftReview.key("  Référentiel   ISO ")).isEqualTo("referentiel iso");
    }
}
