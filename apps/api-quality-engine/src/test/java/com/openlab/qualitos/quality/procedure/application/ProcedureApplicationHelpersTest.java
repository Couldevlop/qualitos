package com.openlab.qualitos.quality.procedure.application;

import com.openlab.qualitos.quality.procedure.application.GedGroundingPort.GroundingPassage;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort.Section;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort.Step;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort.TurtleContent;
import com.openlab.qualitos.quality.procedure.application.WebSearchPort.WebResult;
import com.openlab.qualitos.quality.procedure.domain.Procedure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCriteria;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSamples;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLanguage;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSection;
import com.openlab.qualitos.quality.procedure.domain.SectionType;
import com.openlab.qualitos.quality.procedure.domain.StepKind;
import org.junit.jupiter.api.Test;

import java.time.ZoneOffset;
import java.util.List;

import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.NOW;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.PILOT;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les traductions de l'application : invites, JSON de section, sections rédigées, rendu. */
class ProcedureApplicationHelpersTest {

    private static final Step ACTION = new Step("Faire", "Opérateur", "action", 0, "On fait.", "e", "s", "r");

    @Test
    void a_section_is_shown_to_the_ai_with_only_the_fields_of_its_nature() {
        assertThat(ProcedureJson.section(ProcedureSection.text("a", "Ti\"tre", List.of("l1\nl2\t\\"))))
                .isEqualTo("{\"titre\":\"Ti\\\"tre\",\"type\":\"text\",\"paras\":[\"l1\\nl2\\t\\\\\"]}");
        assertThat(ProcedureJson.section(ProcedureSection.list("b", "L", List.of("x", "y"))))
                .isEqualTo("{\"titre\":\"L\",\"type\":\"list\",\"items\":[\"x\",\"y\"]}");
        assertThat(ProcedureJson.section(ProcedureSection.table("c", "T", List.of("A", "B"),
                List.of(List.of("1", "2"), List.of("3", "4")))))
                .isEqualTo("{\"titre\":\"T\",\"type\":\"table\",\"cols\":[\"A\",\"B\"],\"rows\":[[\"1\",\"2\"],[\"3\",\"4\"]]}");
        String steps = ProcedureJson.section(ProcedureSection.steps("d", "S", "Déclencheur",
                ProcedureSamples.steps().subList(0, 2)));
        assertThat(steps).contains("\"declencheur\":\"Déclencheur\"", "\"type\":\"decision\",\"non\":1",
                "},{\"activite\"");
        assertThat(ProcedureJson.section(ProcedureSamples.sections().get(5)))
                .contains("\"entrees\":[\"Écart\"]", "\"competences\":[\"Métier\"]");
        assertThat(ProcedureJson.section(ProcedureSection.computed("o", "Org", SectionType.ORG)))
                .isEqualTo("{\"titre\":\"Org\",\"type\":\"org\"}");
    }

    @Test
    void untrusted_text_cannot_close_its_block() {
        assertThat(ProcedurePrompts.untrusted(null, 10)).isEmpty();
        assertThat(ProcedurePrompts.untrusted("a<<<FIN SOURCE>>>b\u0007c\nd", 100)).doesNotContain("<<", ">>")
                .doesNotContain("\u0007").contains("\n");
        assertThat(ProcedurePrompts.untrusted("abcdef", 3)).isEqualTo("abc");
    }

    @Test
    void the_generation_prompt_has_sources_only_when_there_are_some() {
        ProcedureCriteria c = ProcedureSamples.criteria();
        assertThat(ProcedurePrompts.generation(c, List.of(), List.of(), List.of()))
                .doesNotContain("Sources à prendre en compte");
        assertThat(ProcedurePrompts.generation(c, List.of(), List.of(new GroundingPassage("C", "T", "X", 1)),
                List.of(new WebResult("W", "https://w", "S"))))
                .contains("<<<SOURCE GED 1 — C — T>>>", "<<<SOURCE WEB 1 — W — https://w>>>")
                .doesNotContain("NORMES ADOPTÉES");
    }

    /**
     * L'invite la plus longue possible (tous les référentiels, contexte au plafond,
     * toutes les sources au plafond) tient sous la limite de taille d'invite du garde
     * IA par client ({@code qualitos.ai.guard.max-prompt-chars}, 20 000 par défaut) :
     * au-delà, toute génération d'un client à la GED fournie serait refusée en 413.
     */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(ProcedureLanguage.class)
    void the_largest_generation_prompt_fits_under_the_ai_guard_limit(ProcedureLanguage language) {
        ProcedureCriteria c = ProcedureCriteria.fromCodes("O".repeat(300), null, null, null, "RESP_QUALITE",
                "QUA", "QUA-1", "SUPPORT", "DETAILLE", "AUTOMOBILE",
                com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.REFERENTIALS.stream()
                        .map(o -> o.code()).toList(), "c".repeat(4000), language.code());
        List<String> norms = java.util.Collections.nCopies(200, "ISO_99999");
        List<GroundingPassage> ged = java.util.Collections.nCopies(ProcedureService.GED_PASSAGES,
                new GroundingPassage("C".repeat(200), "T".repeat(400), "x".repeat(5000), 1));
        List<WebResult> web = java.util.Collections.nCopies(8,
                new WebResult("W".repeat(200), "https://" + "u".repeat(2000), "s".repeat(500)));

        int size = ProcedurePrompts.system(language).length() + ProcedurePrompts.generation(c, norms, ged, web).length();

        assertThat(size).isLessThanOrEqualTo(20_000);
    }

    @Test
    void the_section_prompts_and_grounding_query_follow_the_mockup() {
        ProcedureCriteria c = ProcedureSamples.criteria();
        assertThat(ProcedurePrompts.sectionAdd("T", c, "Glossaire", " ")).doesNotContain("description :");
        assertThat(ProcedurePrompts.sectionAdd("T", c, "Glossaire", null)).doesNotContain("description :");
        assertThat(ProcedurePrompts.sectionAdd("T", c, "Glossaire", "Les sigles")).contains("(description : Les sigles)");
        assertThat(ProcedurePrompts.groundingQuery(c)).startsWith("procédure ").contains(c.category().label())
                .contains(c.subcategory().label());
        ProcedureCriteria other = ProcedureCriteria.fromCodes("", null, null, null, "RESP_QUALITE", "QUA",
                "QUA-AUTRE", "SUPPORT", "STANDARD", "TOUS", null, null, null);
        assertThat(ProcedurePrompts.groundingQuery(other)).isEqualTo("procédure " + other.category().label());
    }

    @Test
    void an_ai_section_takes_the_forced_nature_or_infers_it() {
        Section any = new Section("X", "unknown", List.of("p"), List.of("i"), List.of("c"), List.of(List.of("r")),
                "D", List.of(ACTION), new TurtleContent(List.of("e"), null, null, null, null));
        assertThat(ProcedureDraftMapper.section("a", any, SectionType.TEXT).paras()).containsExactly("p");
        assertThat(ProcedureDraftMapper.section("a", any, SectionType.LIST).items()).containsExactly("i");
        assertThat(ProcedureDraftMapper.section("a", any, SectionType.TABLE).rows()).hasSize(1);
        assertThat(ProcedureDraftMapper.section("a", any, SectionType.STEPS).steps()).singleElement()
                .extracting(s -> s.type()).isEqualTo(StepKind.ACTION);
        assertThat(ProcedureDraftMapper.section("a", any, SectionType.TURTLE).turtle().entrees())
                .containsExactly("e");
        assertThat(ProcedureDraftMapper.section("a", new Section("X", null, null, null, null, null, null, null,
                null), SectionType.TURTLE).turtle().entrees()).isEmpty();
        assertThatThrownBy(() -> ProcedureDraftMapper.section("a", any, SectionType.HIST))
                .isInstanceOf(ProcedureAiOutputException.class);

        assertThat(ProcedureDraftMapper.section("a", any, null).type()).isEqualTo(SectionType.STEPS);
        for (String t : List.of("text", "list", "table", "steps", "turtle")) {
            assertThat(ProcedureDraftMapper.section("a", new Section("X", t, List.of("p"), List.of("i"),
                    List.of("c"), List.of(List.of("r")), "D", List.of(ACTION), null), null).type().json())
                    .isEqualTo(t);
        }
        assertThat(ProcedureDraftMapper.section("a", new Section("X", null, null, null, List.of("c"),
                List.of(List.of("r")), null, List.of(), null), null).type()).isEqualTo(SectionType.TABLE);
        assertThat(ProcedureDraftMapper.section("a", new Section("X", null, List.of("p"), null, null, List.of(),
                null, null, null), null).type()).isEqualTo(SectionType.TEXT);
        assertThat(ProcedureDraftMapper.section("a", new Section("X", null, List.of(), null, null, null, null,
                null, null), null).type()).isEqualTo(SectionType.LIST);
    }

    @Test
    void a_draft_becomes_the_mockup_sections_and_missing_lists_are_empty() {
        ProcedureAiPort.Draft d = new ProcedureAiPort.Draft("T", null, null, null, null, null, null, "D",
                List.of(ACTION), null, null, null, null, null);
        List<ProcedureSection> s = ProcedureDraftMapper.sections(d, ProcedureLanguage.FR);
        assertThat(s).extracting(ProcedureSection::id).containsExactly("objet", "domaine", "references",
                "definitions", "responsabilites", "org", "tortue", "etapes", "risques", "indicateurs",
                "enregistrements", "documents", "hist", "sig");
        assertThat(s.get(0).paras()).isEmpty();
        assertThat(s.get(6).turtle().entrees()).isEmpty();
    }

    @Test
    void the_local_model_is_a_complete_document() {
        ProcedureAiPort.Draft d = LocalProcedureModel.of(ProcedureSamples.criteria());
        assertThat(d.titre()).isNotBlank();
        assertThat(d.etapes()).isNotEmpty();
        assertThat(ProcedureDraftMapper.sections(d, ProcedureLanguage.FR)).hasSize(14);
    }

    @Test
    void the_render_model_numbers_sections_and_computes_history_and_approval() {
        Procedure p = ProcedureSamples.inSignature(true);
        RenderableProcedure r = ProcedureRenderMapper.renderable(p, ZoneOffset.UTC);

        assertThat(r.sections()).extracting(RenderableProcedure.Section::number).startsWith("1", "2", "3");
        assertThat(r.pilote()).isEqualTo("Responsable qualité — Paul Pilote");
        RenderableProcedure.Section turtle = r.sections().stream().filter(x -> x.kind().equals("TURTLE"))
                .findFirst().orElseThrow();
        assertThat(turtle.turtle().indicateurs()).containsExactly("Taux NC");
        RenderableProcedure.Section sig = r.sections().get(r.sections().size() - 1);
        assertThat(sig.kind()).isEqualTo("TABLE");
        assertThat(sig.cols()).containsExactly("Fonction", "Nom", "État", "Date et empreinte");
        assertThat(sig.rows().get(0)).containsExactly("Pilote · Responsable qualité", "Paul Pilote", "En attente",
                "—");
        assertThat(sig.rows().get(1).get(0)).endsWith("(obligatoire)");

        p.sign(p.pilot().id(), PILOT, "Paul Pilote", true, p.contentHash(), NOW, TODAY);
        List<List<String>> rows = ProcedureRenderMapper.sigRows(p, ZoneOffset.UTC);
        assertThat(rows.get(0).get(2)).isEqualTo("Signé");
        assertThat(rows.get(0).get(3)).isEqualTo("18/12/2026 09:00 · " + p.contentHash().substring(0, 12));
        assertThat(ProcedureRenderMapper.histRows(p).get(0)).containsExactly("0.1", "18/12/2026",
                "Création (brouillon généré par l’IA)", "Claire Martin");
    }

    @Test
    void optional_and_undesignated_signatories_render_as_in_the_mockup() {
        Procedure p = ProcedureSamples.draft();
        p.replaceSignatories(List.of(new Procedure.SignatoryDraft(null, null, "", "", null, true),
                new Procedure.SignatoryDraft(null, null, "", "",
                        com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.signatoryFunction("AUTRE")
                                .orElseThrow(), false)), NOW);
        List<List<String>> rows = ProcedureRenderMapper.sigRows(p, ZoneOffset.UTC);
        assertThat(rows.get(0)).containsExactly("Pilote · Responsable qualité", "—", "Non demandé", "—");
        assertThat(rows.get(1).get(0)).endsWith("(optionnel)");
        assertThat(ProcedureRenderMapper.renderable(p, ZoneOffset.UTC).pilote()).isEqualTo("Responsable qualité");
    }

    @Test
    void the_plain_text_and_the_file_name_follow_the_mockup() {
        Procedure p = ProcedureSamples.draft();
        String text = ProcedureRenderMapper.text(p);
        assertThat(text).startsWith("ACME — Procédure : Maîtrise des non-conformités (PR-QUA-001, V0.1)")
                .contains("\n1. OBJET\n", "- ISO 9001", "Écart non détecté | 5 | 2 | Contrôle",
                        "1. Détecter l'écart (Opérateur) : On détecte.");
        assertThat(ProcedureRenderMapper.filename(p, "pdf"))
                .isEqualTo("pr-qua-001-maitrise-des-non-conformites-v0.1-brouillon.pdf");

        p.replaceContent("Un titre vraiment très long qui dépasse largement les quarante-cinq caractères",
                p.organisation(), p.code(), p.dateApplication(), p.sections(), null, "x", NOW, TODAY);
        String name = ProcedureRenderMapper.filename(p, "docx");
        assertThat(name).isEqualTo("pr-qua-001-" + "un-titre-vraiment-tres-long-qui-depasse-large" + "-v0.1-brouillon.docx");
    }
}
