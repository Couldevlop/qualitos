package com.openlab.qualitos.quality.procedure.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.crypto.domain.model.SignatureAlgorithm;
import com.openlab.qualitos.crypto.domain.model.SignatureEnvelope;
import com.openlab.qualitos.quality.aigateway.AiCompletionResult;
import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.blockchain.domain.BlockchainAnchorPort;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.derogation.application.DirectoryUnavailableException;
import com.openlab.qualitos.quality.docs.DocumentDto;
import com.openlab.qualitos.quality.docs.DocumentFileService;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalService;
import com.openlab.qualitos.quality.docs.sealed.domain.SealSource;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApproval;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRefusedException;
import com.openlab.qualitos.quality.ims.domain.port.TenantStandardCodesProvider;
import com.openlab.qualitos.quality.procedure.application.DirectoryPort;
import com.openlab.qualitos.quality.procedure.application.GedPublicationPort;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiOutputException;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort;
import com.openlab.qualitos.quality.procedure.application.ProcedureDirectoryUnavailableException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Les adaptateurs du module, chacun contre le service commun qu'il enveloppe. */
class ProcedureAdaptersTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID USER = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final List<String> REFS = List.of("ISO 9001");

    private final AiGatewayClient gateway = mock(AiGatewayClient.class);
    private final AiProcedureAdapter ai = new AiProcedureAdapter(gateway, new ObjectMapper());

    @AfterEach
    void clear() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    private void answers(String text) {
        AiCompletionResult r = new AiCompletionResult(text, "test", 10, 5);
        when(gateway.complete(anyString(), anyString(), anyInt(), any())).thenReturn(r);
    }

    /** Le minimum qu'exige une rédaction : titre, objet, domaine, une étape. */
    private static final String MINIMAL = "{\"titre\":\"T\",\"objet\":[\"o\"],\"domaine\":[\"d\"],"
            + "\"etapes\":[{\"activite\":\"A\"}]}";

    private static String fixture(String name) {
        try (var in = ProcedureAdaptersTest.class.getResourceAsStream("/procedure/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Le minimum, avec un champ remplacé par du JSON brut. */
    private static String minimalWith(String field, String json) {
        try {
            ObjectMapper m = new ObjectMapper();
            com.fasterxml.jackson.databind.node.ObjectNode o =
                    (com.fasterxml.jackson.databind.node.ObjectNode) m.readTree(MINIMAL);
            o.set(field, m.readTree(json));
            return m.writeValueAsString(o);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }

    // ---------- IA ----------

    @Test
    void a_draft_is_read_from_a_fenced_answer() {
        answers("Voici :\n```json\n{\"titre\":\"T\",\"objet\":[\"o\"],\"domaine\":[\"d\"],\"tortue\":{\"entrees\":[\"e\"]},"
                + "\"declencheur\":\"D\",\"etapes\":[{\"activite\":\"A\",\"responsable\":\"R\",\"type\":\"decision\","
                + "\"non\":\"2\",\"description\":\"d\"},{\"activite\":\"B\",\"non\":1},{\"activite\":\"C\","
                + "\"non\":null},{\"activite\":\"E\"}],\"risques\":[[\"r\",3,\"2\",\"m\"]],"
                + "\"notes\":[\"n\",null],\"documents\":null}\n```");

        ProcedureAiPort.Draft d = ai.draft("sys", "user", 8, REFS);

        verify(gateway).complete("sys", "user", AiProcedureAdapter.DRAFT_TOKENS, ProcedureAiSchemas.draft(8, REFS));
        assertThat(d.titre()).isEqualTo("T");
        assertThat(d.objet()).containsExactly("o");
        assertThat(d.domaine()).containsExactly("d");
        assertThat(d.documents()).isEmpty();
        assertThat(d.tortue().entrees()).containsExactly("e");
        assertThat(d.tortue().sorties()).isEmpty();
        assertThat(d.etapes()).extracting(ProcedureAiPort.Step::non).containsExactly(2, 1, 0, 0);
        assertThat(d.etapes()).extracting(ProcedureAiPort.Step::type)
                .containsExactly("decision", "action", "action", "action");
        assertThat(d.etapes().get(1).responsable()).isEmpty();
        assertThat(d.risques()).containsExactly(List.of("r", "3", "2", "m"));
        assertThat(d.notes()).containsExactly("n", "");
    }

    @Test
    void a_draft_without_turtle_has_none() {
        answers(minimalWith("tortue", "null"));
        assertThat(ai.draft("s", "u", 1, REFS).tortue()).isNull();
    }

    @Test
    void a_section_is_read_with_the_mockup_field_names() {
        answers("{\"titre\":\"S\",\"type\":\"steps\",\"decl\":\"Quand\",\"steps\":[{\"activite\":\"A\"}],"
                + "\"entrees\":[\"e\"]}");
        ProcedureAiPort.Section s = ai.section("s", "u", null);
        verify(gateway).complete("s", "u", AiProcedureAdapter.SECTION_TOKENS, ProcedureAiSchemas.section(null));
        assertThat(s.declencheur()).isEqualTo("Quand");
        assertThat(s.steps()).hasSize(1);
        assertThat(s.turtle().entrees()).containsExactly("e");

        answers("{\"declencheur\":\"Prioritaire\",\"decl\":\"Non\"}");
        assertThat(ai.section("s", "u", null).declencheur()).isEqualTo("Prioritaire");

        answers("{\"Titre\":\"S\",\"type\":\"table\",\"cols\":[\"a\",\"b\",\"c\"],\"rows\":[[\"1\"],[\"1\",\"2\",\"3\"]]}");
        assertThat(ai.section("s", "u", null).rows()).hasSize(2);
    }

    @Test
    void a_wrongly_shaped_answer_is_refused_whole() {
        for (String bad : List.of("pas de json", "}{", "{oops}", "[1,2]", minimalWith("objet", "\"texte\""),
                minimalWith("objet", "[{\"a\":1}]"), minimalWith("risques", "[\"ligne\"]"),
                minimalWith("etapes", "[\"x\"]"), minimalWith("tortue", "[\"x\"]"),
                minimalWith("titre", "{\"a\":1}"))) {
            answers(bad);
            assertThatThrownBy(() -> ai.draft("s", "u", 1, REFS)).as(bad).isInstanceOf(ProcedureAiOutputException.class)
                    .hasMessage(AiProcedureAdapter.UNUSABLE);
        }
        assertThatThrownBy(() -> ai.parse(null)).isInstanceOf(ProcedureAiOutputException.class);
    }

    /**
     * Non-régression : la réponse réelle de Lucie-7B (Ollama, préprod, invite de
     * génération sans {@code format}), telle quelle. Ce n'est pas du JSON
     * ({@code "durée de conservation":5 ans}) et sa forme est fausse (objets à la place
     * des paragraphes et des lignes) : elle reste refusée, la tolérance sur les clés n'y
     * change rien.
     */
    @Test
    void the_real_unconstrained_local_model_answer_is_refused() {
        answers(fixture("lucie-7b-sans-format.txt"));
        assertThatThrownBy(() -> ai.draft("s", "u", 1, REFS)).isInstanceOf(ProcedureAiOutputException.class)
                .hasMessage(AiProcedureAdapter.UNUSABLE);

        // Même rendue en JSON valide, sa forme la fait refuser.
        answers(fixture("lucie-7b-sans-format.txt").replace(":5 ans", ":\"5 ans\"").replace(":3 ans", ":\"3 ans\""));
        assertThatThrownBy(() -> ai.draft("s", "u", 1, REFS)).isInstanceOf(ProcedureAiOutputException.class);
    }

    /**
     * La réponse réelle de Lucie-7B contrainte par le schéma (captée en préprod le
     * 2026-12-19) : bien formée, mais elle recopie les valeurs d'exemple de l'invite.
     * Elle est refusée, et le refus dit pourquoi.
     */
    @Test
    void the_real_schema_constrained_local_model_answer_is_refused_as_a_template_echo() {
        answers(fixture("lucie-7b-avec-schema.json"));

        assertThatThrownBy(() -> ai.draft("s", "u", 1, REFS)).isInstanceOf(ProcedureAiOutputException.class)
                .hasMessage("Réponse non exploitable : le modèle a recopié le gabarit de l'invite "
                        + "(« paragraphe rédigé », champ objet).");
    }

    /** Chaque valeur d'exemple, à sa place, sans égard pour les espaces, la casse ni les accents. */
    @Test
    void every_echoed_example_value_is_refused_at_its_place() {
        for (String[] c : List.of(new String[]{"objet", "[\" PARAGRAPHE REDIGE \"]", "objet"},
                new String[]{"domaine", "[\"Paragraphe rédigé\"]", "domaine"},
                new String[]{"definitions", "[[\"Terme\",\"vrai\"]]", "definitions#0"},
                new String[]{"definitions", "[[\"Audit\",\" Définition\"]]", "definitions#1"},
                new String[]{"responsabilites", "[[\"fonction\",\"x\"]]", "responsabilites#0"},
                new String[]{"etapes", "[{\"activite\":\"A\",\"description\":\" Deux phrases rédigées\"}]",
                        "etapes.description"},
                new String[]{"risques", "[[\"r\",\"3\",\"3\",\"Maitrise\"]]", "risques#3"},
                new String[]{"indicateurs", "[[\"i\",\"Formule\",\"c\",\"f\"]]", "indicateurs#1"},
                new String[]{"enregistrements", "[[\"e\",\"r\",\"l\",\"durée de conservation\"]]",
                        "enregistrements#3"},
                new String[]{"notes", "[\"point a faire confirmer par le relecteur\"]", "notes"})) {
            answers(minimalWith(c[0], c[1]));
            assertThatThrownBy(() -> ai.draft("s", "u", 1, REFS)).as(c[2]).isInstanceOf(ProcedureAiOutputException.class)
                    .hasMessageContaining("champ " + c[2] + ").");
        }
    }

    /** Ce qui n'est pas une valeur d'exemple à sa place passe : nombres, nature d'étape, extraits, autre colonne. */
    @Test
    void values_that_are_not_an_echo_at_their_place_are_kept() {
        for (String[] c : List.of(new String[]{"definitions", "[[\"Enregistrement\",\"Preuve d'une activité\"]]"},
                new String[]{"risques", "[[\"Retard\",\"3\",\"3\",\"Relance\"]]"},
                new String[]{"etapes", "[{\"activite\":\"A\",\"type\":\"action\",\"description\":\"Deux phrases "
                        + "rédigées par le pilote.\"}]"},
                new String[]{"objet", "[\"Paragraphe rédigé avec soin.\"]"},
                new String[]{"notes", "[\"Point à faire confirmer par le releveur\"]"},
                new String[]{"documents", "[\"terme\"]"})) {
            answers(minimalWith(c[0], c[1]));
            assertThat(ai.draft("s", "u", 1, REFS)).as(c[0]).isNotNull();
        }
        assertThat(AiProcedureAdapter.templateValues().keySet()).containsExactlyInAnyOrder("objet", "domaine",
                "definitions#0", "definitions#1", "responsabilites#0", "responsabilites#1", "etapes.description",
                "risques#0", "risques#3", "indicateurs#0", "indicateurs#1", "indicateurs#2", "indicateurs#3",
                "enregistrements#0", "enregistrements#1", "enregistrements#2", "enregistrements#3", "notes");
        assertThatThrownBy(() -> AiProcedureAdapter.templateValues("{oops")).isInstanceOf(IllegalStateException.class);
    }

    /** Les clés du modèle local, espaces de tête, casse et accents compris, sont lues ; une clé inconnue est ignorée. */
    @Test
    void keys_are_read_whatever_their_spacing_case_or_accents() {
        answers("{\" Titre\":\" Sélection\",\" objet\":[\"o\"],\"DOMAINE \":[\"d\"],\" références\":[\"ISO 9001\"],"
                + "\" définitions\":[[\"t\",\"d\"]],\" responsabilités\":[[\"f\",\"r\"]],"
                + "\" tortue\":{\" entrées\":[\"e\"],\" méthodes\":[\"m\"],\" compétences\":[\"c\"]},"
                + "\" déclencheur\":\"D\",\" torture\":{},\" Étapes\":[{\" activité\":\"A\",\" type\":\" action\"},"
                + "{\" Activité\":\"B ?\",\" type\":\" Décision\",\" non\":1,\" entrée\":\"x\"}],"
                + "\" risques\":[[\"r\",\" 4\",\"2\",\"m\"]]}");

        ProcedureAiPort.Draft d = ai.draft("s", "u", 1, REFS);

        assertThat(d.titre()).isEqualTo(" Sélection");
        assertThat(d.domaine()).containsExactly("d");
        assertThat(d.references()).containsExactly("ISO 9001");
        assertThat(d.definitions()).containsExactly(List.of("t", "d"));
        assertThat(d.responsabilites()).containsExactly(List.of("f", "r"));
        assertThat(d.tortue().entrees()).containsExactly("e");
        assertThat(d.tortue().methodes()).containsExactly("m");
        assertThat(d.tortue().competences()).containsExactly("c");
        assertThat(d.declencheur()).isEqualTo("D");
        assertThat(d.etapes()).extracting(ProcedureAiPort.Step::type).containsExactly("action", "decision");
        assertThat(d.etapes().get(1).entree()).isEqualTo("x");
        assertThat(AiProcedureAdapter.key("  Références ")).isEqualTo("references");
    }

    @Test
    void two_keys_that_normalise_alike_are_refused() {
        for (String bad : List.of("{\"titre\":\"a\",\" titre\":\"b\"}", "{\"x\":{\"Entrée\":\"a\",\"entree\":\"b\"}}")) {
            answers(bad);
            assertThatThrownBy(() -> ai.draft("s", "u", 1, REFS)).as(bad).isInstanceOf(ProcedureAiOutputException.class);
        }
    }

    /** Strict sur le fond : sections exigées, largeur des lignes, notes de risque, nature et retour des étapes. */
    @Test
    void the_substance_stays_strict() {
        List<String> bad = List.of(
                minimalWith("objet", "[]"), minimalWith("objet", "[\" \"]"), minimalWith("domaine", "null"),
                minimalWith("etapes", "[]"),
                minimalWith("definitions", "[[\"terme\"]]"), minimalWith("responsabilites", "[[\"a\",\"b\",\"c\"]]"),
                minimalWith("indicateurs", "[[\"i\",\"f\",\"c\"]]"), minimalWith("enregistrements", "[[\"e\"]]"),
                minimalWith("risques", "[[\"r\",\"0\",\"3\",\"m\"]]"), minimalWith("risques", "[[\"r\",\"3\",6,\"m\"]]"),
                minimalWith("risques", "[[\"r\",\"élevée\",\"3\",\"m\"]]"), minimalWith("risques", "[[\"r\",\"3\",\"3\"]]"),
                minimalWith("etapes", "[{\"activite\":\" \"}]"),
                minimalWith("etapes", "[{\"activite\":\"A\",\"type\":\"boucle\"}]"),
                minimalWith("etapes", "[{\"activite\":\"A\",\"non\":2}]"),
                minimalWith("etapes", "[{\"activite\":\"A\",\"non\":-1}]"),
                minimalWith("etapes", "[{\"activite\":\"A\",\"non\":1.6}]"),
                minimalWith("etapes", "[{\"activite\":\"A\",\"non\":true}]"),
                minimalWith("etapes", "[{\"activite\":\"A\",\"non\":\"x\"}]"),
                minimalWith("etapes", "[{\"activite\":\"A\",\"non\":99999999999}]"));
        for (String b : bad) {
            answers(b);
            assertThatThrownBy(() -> ai.draft("s", "u", 1, REFS)).as(b).isInstanceOf(ProcedureAiOutputException.class)
                    .hasMessage(AiProcedureAdapter.UNUSABLE);
        }
        answers(MINIMAL);
        assertThat(ai.draft("s", "u", 1, REFS).etapes()).hasSize(1);
        // Un titre vide prend, dans le domaine, le libellé de la sous-catégorie.
        answers(minimalWith("titre", "null"));
        assertThat(ai.draft("s", "u", 1, REFS).titre()).isEmpty();
    }

    /** Une section réécrite garde la lecture de la maquette : la rigueur de la rédaction ne s'y applique pas. */
    @Test
    void a_rewritten_section_keeps_the_mockup_reading_of_its_steps() {
        answers("{\"titre\":\"S\",\"type\":\"steps\",\"steps\":[{\"activite\":\" \",\"type\":\"decision\","
                + "\"non\":0},{\"activite\":\"B\",\"non\":1.6},{\"activite\":\"C\",\"non\":\"x\"},"
                + "{\"activite\":\"E\",\"non\":true,\"type\":\"boucle\"},{\"activite\":\"F\",\"non\":\"3\"}]}");

        ProcedureAiPort.Section s = ai.section("s", "u", null);

        assertThat(s.steps()).extracting(ProcedureAiPort.Step::non).containsExactly(0, 2, 0, 0, 3);
        assertThat(s.steps()).extracting(ProcedureAiPort.Step::type)
                .containsExactly("decision", "", "", "boucle", "");
        answers("{\"steps\":[\"x\"]}");
        assertThatThrownBy(() -> ai.section("s", "u", null)).isInstanceOf(ProcedureAiOutputException.class);
    }

    /**
     * De bout en bout, et sans faux positif : le modèle local de la maquette (gabarit
     * écrit à la main, pas une réponse d'un modèle), rendu comme une réponse de l'IA, est
     * lu puis devient un brouillon de procédure.
     */
    @Test
    void the_mockup_local_model_read_as_an_answer_becomes_a_procedure_draft() throws Exception {
        var criteria = com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.criteria();
        answers(new ObjectMapper().writeValueAsString(
                com.openlab.qualitos.quality.procedure.application.LocalProcedureModel.of(criteria)));

        ProcedureAiPort.Draft d = ai.draft("s", "u", criteria.detail().minSteps(), criteria.allowedReferences());
        com.openlab.qualitos.quality.procedure.domain.Procedure p =
                com.openlab.qualitos.quality.procedure.domain.Procedure.draft(UUID.randomUUID(), TENANT, "PR-QUA-001",
                        d.titre(), com.openlab.qualitos.quality.procedure.domain.GenerationMode.AI, criteria,
                        com.openlab.qualitos.quality.procedure.application.ProcedureDraftMapper.sections(d,
                                criteria.language()), d.notes(),
                        List.of(), USER, "Claire", Instant.parse("2026-12-19T09:00:00Z"),
                        java.time.LocalDate.parse("2026-12-19"));

        assertThat(p.titre()).isEqualTo(criteria.subcategory().label());
        assertThat(p.sections()).filteredOn(x -> "etapes".equals(x.id())).singleElement()
                .satisfies(x -> assertThat(x.steps()).hasSize(6));
        assertThat(p.sections()).filteredOn(x -> "risques".equals(x.id())).singleElement()
                .satisfies(x -> assertThat(x.rows()).hasSize(4));
    }

    /** L'invite de génération montre la forme dont viennent les valeurs d'exemple, telle quelle. */
    @Test
    void the_generation_prompt_shows_the_draft_form_verbatim() {
        assertThat(com.openlab.qualitos.quality.procedure.application.ProcedurePrompts.generation(
                com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.criteria(), List.of(), List.of(),
                List.of())).contains("de cette forme :\n"
                + com.openlab.qualitos.quality.procedure.application.ProcedurePrompts.DRAFT_FORM + "\nRègles : ");
    }

    /** Le schéma envoyé suit les clés de l'invite, dans leur ordre, et tient sous la borne d'ai-service. */
    @Test
    @SuppressWarnings("unchecked")
    void the_draft_schema_follows_the_prompt_keys() throws Exception {
        Map<String, Object> s = ProcedureAiSchemas.draft(8, REFS);
        Map<String, Object> props = (Map<String, Object>) s.get("properties");
        List<String> keys = List.of("titre", "objet", "domaine", "references", "definitions", "responsabilites",
                "tortue", "declencheur", "etapes", "risques", "indicateurs", "enregistrements", "documents",
                "notes");
        assertThat(props.keySet()).containsExactlyElementsOf(keys);
        assertThat((List<String>) s.get("required")).containsExactlyElementsOf(keys);
        for (String k : keys) {
            assertThat(com.openlab.qualitos.quality.procedure.application.ProcedurePrompts.DRAFT_FORM)
                    .contains("\"" + k + "\":");
        }
        Map<String, Object> risk = (Map<String, Object>) ((Map<String, Object>) props.get("risques")).get("items");
        assertThat((List<Object>) risk.get("prefixItems")).hasSize(4);
        assertThat(((Map<String, Object>) props.get("definitions")).get("minItems")).isEqualTo(4);
        assertThat(new ObjectMapper().writeValueAsString(s).length()).isLessThan(4000);
    }

    /**
     * Les références du schéma sont une énumération des libellés admis, sans doublon, au
     * plus autant que de libellés ; tous les référentiels cochés au niveau le plus
     * détaillé, le schéma tient encore sous la borne d'ai-service (4 000 caractères).
     */
    @Test
    @SuppressWarnings("unchecked")
    void the_draft_schema_limits_references_to_the_allowed_labels() throws Exception {
        Map<String, Object> refs = (Map<String, Object>) ((Map<String, Object>) ProcedureAiSchemas
                .draft(8, List.of("ISO 9001", "ISO 14001", "ISO 9001")).get("properties")).get("references");
        Map<String, Object> item = (Map<String, Object>) refs.get("items");
        assertThat(item).containsEntry("type", "string");
        assertThat((List<String>) item.get("enum")).containsExactly("ISO 9001", "ISO 14001");
        assertThat(refs).containsEntry("minItems", 1).containsEntry("maxItems", 2);

        List<String> all = com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.REFERENTIALS.stream()
                .map(com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.Option::label).toList();
        for (int steps : List.of(1, 11, com.openlab.qualitos.quality.procedure.domain.ProcedureSection.MAX_STEPS)) {
            assertThat(new ObjectMapper().writeValueAsString(ProcedureAiSchemas.draft(steps, all)).length())
                    .as("schéma à %d étapes, tous référentiels", steps).isLessThanOrEqualTo(4000);
        }
        assertThatThrownBy(() -> ProcedureAiSchemas.draft(8, List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ProcedureAiSchemas.draft(8, null)).isInstanceOf(IllegalArgumentException.class);
    }

    /** La rédaction transmet à la passerelle le schéma des références admises par les critères. */
    @Test
    void a_draft_sends_the_schema_of_the_allowed_references() {
        answers(MINIMAL);
        List<String> allowed = List.of("ISO 9001", "IATF 16949");

        ai.draft("s", "u", 1, allowed);

        verify(gateway).complete("s", "u", AiProcedureAdapter.DRAFT_TOKENS, ProcedureAiSchemas.draft(1, allowed));
    }

    /**
     * Un retour « non » conforme au schéma passe toujours la lecture : il ne dépasse pas
     * le nombre minimal d'étapes, que le schéma impose aussi.
     */
    @Test
    @SuppressWarnings("unchecked")
    void the_schema_return_bound_never_exceeds_the_step_count() {
        for (var level : com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.DetailLevel.values()) {
            Map<String, Object> etapes = (Map<String, Object>) ((Map<String, Object>) ProcedureAiSchemas
                    .draft(level.minSteps(), REFS).get("properties")).get("etapes");
            Map<String, Object> step = (Map<String, Object>) etapes.get("items");
            Map<String, Object> non = (Map<String, Object>) ((Map<String, Object>) step.get("properties")).get("non");
            assertThat(etapes.get("minItems")).isEqualTo(level.minSteps());
            assertThat(non.get("maximum")).isEqualTo(level.minSteps());
        }
        assertThat(com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.DetailLevel.STANDARD.steps())
                .isEqualTo("8 à 10 étapes");
        assertThatThrownBy(() -> ProcedureAiSchemas.draft(0, REFS)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ProcedureAiSchemas.draft(41, REFS)).isInstanceOf(IllegalArgumentException.class);
    }

    /** Réécriture et ajout de section : un schéma borné, aux clés de la section. */
    @Test
    @SuppressWarnings("unchecked")
    void section_schemas_carry_the_keys_of_their_nature() throws Exception {
        Map<com.openlab.qualitos.quality.procedure.domain.SectionType, List<String>> expected = Map.of(
                com.openlab.qualitos.quality.procedure.domain.SectionType.TEXT, List.of("titre", "type", "paras"),
                com.openlab.qualitos.quality.procedure.domain.SectionType.LIST, List.of("titre", "type", "items"),
                com.openlab.qualitos.quality.procedure.domain.SectionType.TABLE,
                List.of("titre", "type", "cols", "rows"),
                com.openlab.qualitos.quality.procedure.domain.SectionType.STEPS,
                List.of("titre", "type", "declencheur", "steps"),
                com.openlab.qualitos.quality.procedure.domain.SectionType.TURTLE,
                List.of("titre", "type", "entrees", "sorties", "ressources", "methodes", "competences"));
        for (var e : expected.entrySet()) {
            Map<String, Object> s = ProcedureAiSchemas.section(e.getKey());
            assertThat(((Map<String, Object>) s.get("properties")).keySet()).as(e.getKey().name())
                    .containsExactlyElementsOf(e.getValue());
            assertThat((Map<String, Object>) ((Map<String, Object>) s.get("properties")).get("type"))
                    .containsEntry("enum", List.of(e.getKey().json()));
        }
        List<Object> any = (List<Object>) ProcedureAiSchemas.section(null).get("anyOf");
        assertThat(any).containsExactly(
                ProcedureAiSchemas.section(com.openlab.qualitos.quality.procedure.domain.SectionType.TEXT),
                ProcedureAiSchemas.section(com.openlab.qualitos.quality.procedure.domain.SectionType.LIST),
                ProcedureAiSchemas.section(com.openlab.qualitos.quality.procedure.domain.SectionType.TABLE));
        assertThat(new ObjectMapper().writeValueAsString(ProcedureAiSchemas.section(null)).length())
                .isLessThan(4000);
        for (var t : List.of(com.openlab.qualitos.quality.procedure.domain.SectionType.HIST,
                com.openlab.qualitos.quality.procedure.domain.SectionType.SIG,
                com.openlab.qualitos.quality.procedure.domain.SectionType.ORG)) {
            assertThatThrownBy(() -> ProcedureAiSchemas.section(t)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    /** Une réécriture envoie le schéma de la nature imposée. */
    @Test
    void a_rewrite_sends_the_schema_of_its_nature() {
        answers("{\"titre\":\"S\",\"type\":\"list\",\"items\":[\"a\"]}");
        ai.section("s", "u", com.openlab.qualitos.quality.procedure.domain.SectionType.LIST);
        verify(gateway).complete("s", "u", AiProcedureAdapter.SECTION_TOKENS,
                ProcedureAiSchemas.section(com.openlab.qualitos.quality.procedure.domain.SectionType.LIST));
    }

    private static DocumentDto.VersionResponse version(UUID id, int number) {
        return new DocumentDto.VersionResponse(id, null, number, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, List.of());
    }

    private static DocumentDto.DocumentResponse document(UUID id, String code,
                                                         List<DocumentDto.VersionResponse> versions) {
        return new DocumentDto.DocumentResponse(id, TENANT, code, "T", null, DocumentType.PROCEDURE, null, USER,
                null, false, null, null, versions, null, null, null, null, null);
    }

    // ---------- GED ----------

    private static final GedPublicationPort.SealProof SEAL = new GedPublicationPort.SealProof(UUID.randomUUID(),
            "1.0", "a".repeat(64), "{}", "enveloppe", "tx-1", List.of(new GedPublicationPort.SignedBy(USER, "Claire",
            "Responsable qualité", Instant.parse("2026-12-10T09:00:00Z"), "a".repeat(64))));

    @Test
    void a_first_publication_creates_the_procedure_document_with_its_pdf() {
        DocumentService documents = mock(DocumentService.class);
        DocumentFileService files = mock(DocumentFileService.class);
        UUID doc = UUID.randomUUID();
        UUID v1 = UUID.randomUUID();
        UUID v2 = UUID.randomUUID();
        when(documents.createDocument(any())).thenReturn(document(doc, "PR-QUA-001",
                List.of(version(v2, 2), version(v1, 1))));
        UUID process = UUID.randomUUID();
        byte[] pdf = "%PDF".getBytes(StandardCharsets.US_ASCII);

        SealedApprovalService sealed = mock(SealedApprovalService.class);

        GedPublicationPort.Published out = new GedPublicationAdapter(documents, files, sealed).publish(
                new GedPublicationPort.PublishRequest(null, "PR-QUA-001", "Titre", "Desc", USER, process, "texte",
                        "note", pdf, "f.pdf", SEAL));

        ArgumentCaptor<DocumentDto.CreateDocumentRequest> req =
                ArgumentCaptor.forClass(DocumentDto.CreateDocumentRequest.class);
        verify(documents).createDocument(req.capture());
        assertThat(req.getValue().type()).isEqualTo(DocumentType.PROCEDURE);
        assertThat(req.getValue().processId()).isEqualTo(process);
        assertThat(req.getValue().ownerId()).isEqualTo(USER);
        assertThat(req.getValue().initialContent()).isEqualTo("texte");
        // Le sceau est vérifié AVANT le dépôt, puis accepté sur la version déposée.
        InOrder order = inOrder(sealed, documents, files);
        ArgumentCaptor<SealedApproval> approval = ArgumentCaptor.forClass(SealedApproval.class);
        order.verify(sealed).verify(approval.capture());
        order.verify(documents).createDocument(any());
        order.verify(files).upload(doc, v2, GedPublicationAdapter.PDF, "f.pdf", pdf);
        order.verify(sealed).accept(eq(doc), eq(v2), same(approval.getValue()));
        assertThat(approval.getValue().source()).isEqualTo(SealSource.PROCEDURE);
        assertThat(approval.getValue().sourceId()).isEqualTo(SEAL.procedureId());
        assertThat(approval.getValue().sourceVersion()).isEqualTo("1.0");
        assertThat(approval.getValue().sealedHash()).isEqualTo(SEAL.sealedHash());
        assertThat(approval.getValue().sealedContent()).isEqualTo("{}");
        assertThat(approval.getValue().sealSignature()).isEqualTo("enveloppe");
        assertThat(approval.getValue().anchorTxRef()).isEqualTo("tx-1");
        assertThat(approval.getValue().signatories()).singleElement().satisfies(s -> {
            assertThat(s.accountId()).isEqualTo(USER);
            assertThat(s.displayName()).isEqualTo("Claire");
            assertThat(s.function()).isEqualTo("Responsable qualité");
        });
        assertThat(out).isEqualTo(new GedPublicationPort.Published(doc, "PR-QUA-001"));
    }

    @Test
    void an_unverifiable_seal_leaves_nothing_in_the_ged() {
        DocumentService documents = mock(DocumentService.class);
        DocumentFileService files = mock(DocumentFileService.class);
        SealedApprovalService sealed = mock(SealedApprovalService.class);
        doThrow(new SealedApprovalRefusedException("refus")).when(sealed).verify(any());
        GedPublicationAdapter adapter = new GedPublicationAdapter(documents, files, sealed);

        assertThatThrownBy(() -> adapter.publish(new GedPublicationPort.PublishRequest(null, "C", "T", "D", USER,
                UUID.randomUUID(), "t", "n", new byte[]{1}, "f.pdf", SEAL)))
                .isInstanceOf(SealedApprovalRefusedException.class);
        verifyNoInteractions(documents, files);
        verify(sealed, never()).accept(any(), any(), any());
    }

    @Test
    void a_missing_seal_or_signatory_list_maps_to_nothing_the_ged_can_accept() {
        assertThat(GedPublicationAdapter.approval(null)).isNull();
        assertThat(GedPublicationAdapter.approval(new GedPublicationPort.SealProof(UUID.randomUUID(), "1.0", "h",
                "{}", "s", "a", null)).signatories()).isEmpty();
    }

    @Test
    void a_created_document_without_version_is_an_error() {
        DocumentService documents = mock(DocumentService.class);
        when(documents.createDocument(any())).thenReturn(document(UUID.randomUUID(), "C", List.of()));
        GedPublicationAdapter adapter = new GedPublicationAdapter(documents, mock(DocumentFileService.class),
                mock(SealedApprovalService.class));
        assertThatThrownBy(() -> adapter.publish(new GedPublicationPort.PublishRequest(null, "C", "T", "D", USER,
                UUID.randomUUID(), "t", "n", new byte[0], "f.pdf", SEAL))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void a_later_publication_adds_a_version_to_the_same_document() {
        DocumentService documents = mock(DocumentService.class);
        DocumentFileService files = mock(DocumentFileService.class);
        UUID doc = UUID.randomUUID();
        UUID v = UUID.randomUUID();
        when(documents.createVersion(eq(doc), any())).thenReturn(version(v, 2));
        when(documents.findById(doc)).thenReturn(document(doc, "PR-QUA-001", List.of()));
        byte[] pdf = {1};

        SealedApprovalService sealed = mock(SealedApprovalService.class);

        GedPublicationPort.Published out = new GedPublicationAdapter(documents, files, sealed).publish(
                new GedPublicationPort.PublishRequest(doc, "PR-QUA-001", "T", "D", USER, UUID.randomUUID(), "texte",
                        "note", pdf, "f.pdf", SEAL));

        ArgumentCaptor<DocumentDto.CreateVersionRequest> req =
                ArgumentCaptor.forClass(DocumentDto.CreateVersionRequest.class);
        verify(documents).createVersion(eq(doc), req.capture());
        assertThat(req.getValue().content()).isEqualTo("texte");
        assertThat(req.getValue().changeNote()).isEqualTo("note");
        verify(files).upload(doc, v, GedPublicationAdapter.PDF, "f.pdf", pdf);
        verify(sealed).accept(eq(doc), eq(v), any(SealedApproval.class));
        assertThat(out.code()).isEqualTo("PR-QUA-001");
    }

    // ---------- contexte ----------

    @Test
    void the_tenant_comes_from_the_token_context() {
        ProcedureContextAdapters.Tenant tenant = new ProcedureContextAdapters.Tenant();
        assertThatThrownBy(tenant::requireTenantId).isInstanceOf(MissingTenantContextException.class);
        TenantContext.setTenantId(TENANT.toString());
        assertThat(tenant.requireTenantId()).isEqualTo(TENANT);
    }

    @Test
    void the_actor_comes_from_the_token() {
        ProcedureContextAdapters.Actor actor = new ProcedureContextAdapters.Actor();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("t").header("alg", "RS256").subject(USER.toString()).build(), List.of()));
        assertThat(actor.currentUserId()).isEqualTo(USER);
        assertThat(actor.currentUserName()).isEmpty();

        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("t").header("alg", "RS256").subject(USER.toString()).claim("name", "Claire")
                        .build(), List.of()));
        assertThat(actor.currentUserName()).isEqualTo("Claire");
    }

    @Test
    void the_audit_line_is_a_user_or_system_event_on_the_procedure() {
        AuditEventService events = mock(AuditEventService.class);
        ProcedureContextAdapters.Audit audit = new ProcedureContextAdapters.Audit(events);
        UUID id = UUID.randomUUID();

        audit.record(TENANT, USER, "procedure.signed", id, "résumé");
        audit.record(TENANT, null, "procedure.generated", id, "résumé");

        ArgumentCaptor<AuditEventDto.RecordEventRequest> req =
                ArgumentCaptor.forClass(AuditEventDto.RecordEventRequest.class);
        verify(events, org.mockito.Mockito.times(2)).recordForTenant(eq(TENANT), req.capture());
        assertThat(req.getAllValues().get(0).actorType()).isEqualTo(ActorType.USER);
        assertThat(req.getAllValues().get(0).resourceType()).isEqualTo("procedure");
        assertThat(req.getAllValues().get(0).resourceId()).isEqualTo(id);
        assertThat(req.getAllValues().get(1).actorType()).isEqualTo(ActorType.SYSTEM);
    }

    @Test
    void the_seal_signs_then_anchors_the_approved_fingerprint() {
        HybridSignatureService signer = mock(HybridSignatureService.class);
        BlockchainAnchorPort blockchain = mock(BlockchainAnchorPort.class);
        SignatureEnvelope envelope = new SignatureEnvelope(SignatureEnvelope.CURRENT_VERSION, "hybride-test",
                "cle-test", Instant.parse("2026-12-18T09:00:00Z"),
                List.of(new SignatureEnvelope.Part(SignatureAlgorithm.ED25519, new byte[]{1, 2, 3},
                        new byte[]{4, 5, 6})));
        String sha = "ab".repeat(32);
        UUID procedure = UUID.fromString("33333333-3333-3333-3333-333333333333");
        // Le format que la GED revérifie : contexte, client, procédure, version approuvée, empreinte.
        String message = "procedure:" + TENANT + ":" + procedure + ":1.0:" + sha;
        when(signer.sign("procedure", message.getBytes(StandardCharsets.UTF_8))).thenReturn(envelope);
        // La chaîne reçoit l'empreinte du contenu approuvé.
        when(blockchain.submitRoot(TENANT, sha)).thenReturn("tx-9");

        var seal = new ProcedureContextAdapters.Seal(signer, blockchain).seal(TENANT, procedure, "1.0", sha);

        assertThat(seal.signature()).isEqualTo(envelope.encode());
        assertThat(seal.anchorTxRef()).isEqualTo("tx-9");
        assertThat(ProcedureContextAdapters.Seal.signedMessage(TENANT, procedure, "1.0", sha)).isEqualTo(message);
    }

    @Test
    void the_seal_signs_for_real_under_the_procedure_suite() {
        // La vraie suite : un contexte absent du registre ferait lever la signature,
        // et l'approbation échouerait toujours (le double ci-dessus ne le voit pas).
        HybridSignatureService real = new HybridSignatureService(
                new com.openlab.qualitos.crypto.application.CryptoSuiteConfig(),
                List.<com.openlab.qualitos.crypto.domain.port.SignatureProvider>of(
                        new com.openlab.qualitos.crypto.infrastructure.BouncyCastleSignatureProvider(
                                SignatureAlgorithm.ED25519),
                        new com.openlab.qualitos.crypto.infrastructure.BouncyCastleSignatureProvider(
                                SignatureAlgorithm.ML_DSA_65)),
                new com.openlab.qualitos.crypto.infrastructure.InMemorySigningKeyProvider("platform-v1",
                        algo -> new com.openlab.qualitos.crypto.infrastructure.BouncyCastleSignatureProvider(algo)
                                .generateKeyPair()),
                java.time.Clock.systemUTC());
        BlockchainAnchorPort blockchain = mock(BlockchainAnchorPort.class);
        when(blockchain.submitRoot(eq(TENANT), anyString())).thenReturn("tx-1");
        UUID procedure = UUID.randomUUID();
        String sha = "cd".repeat(32);

        var seal = new ProcedureContextAdapters.Seal(real, blockchain).seal(TENANT, procedure, "2.0", sha);

        SignatureEnvelope envelope = SignatureEnvelope.decode(seal.signature());
        assertThat(envelope.parts()).hasSize(2);
        assertThat(real.verify(ProcedureContextAdapters.Seal.signedMessage(TENANT, procedure, "2.0", sha)
                .getBytes(StandardCharsets.UTF_8), envelope)).isTrue();
        assertThat(real.verify(ProcedureContextAdapters.Seal.signedMessage(TENANT, procedure, "1.0", sha)
                .getBytes(StandardCharsets.UTF_8), envelope)).isFalse();
    }

    @Test
    void the_directory_reads_name_and_email_and_says_when_it_is_down() {
        var core = mock(com.openlab.qualitos.quality.derogation.application.DirectoryPort.class);
        UUID known = UUID.randomUUID();
        UUID noMail = UUID.randomUUID();
        UUID down = UUID.randomUUID();
        when(core.displayNameOf(known)).thenReturn(Optional.of("Paul"));
        when(core.emailOf(known)).thenReturn(Optional.of("paul@acme.test"));
        when(core.displayNameOf(noMail)).thenReturn(Optional.of("Odile"));
        when(core.emailOf(noMail)).thenReturn(Optional.empty());
        when(core.displayNameOf(down)).thenThrow(new DirectoryUnavailableException("annuaire injoignable", null));
        ProcedureContextAdapters.Directory directory = new ProcedureContextAdapters.Directory(core);

        assertThat(directory.find(known)).contains(new DirectoryPort.Person("Paul", "paul@acme.test"));
        assertThat(directory.find(noMail)).contains(new DirectoryPort.Person("Odile", ""));
        assertThat(directory.find(UUID.randomUUID())).isEmpty();
        assertThatThrownBy(() -> directory.find(down)).isInstanceOf(ProcedureDirectoryUnavailableException.class);
    }

    @Test
    void screening_reads_one_verdict_per_fragment_and_refuses_a_malformed_answer() {
        ProcedureContextAdapters.Screening screening = new ProcedureContextAdapters.Screening(gateway);
        when(gateway.screenPrompts(List.of("a", "b"))).thenReturn(java.util.Map.of("results", List.of(
                java.util.Map.of("suspicious", false), java.util.Map.of("suspicious", true))));
        assertThat(screening.suspicious(List.of("a", "b"))).containsExactly(false, true);

        when(gateway.screenPrompts(List.of("c"))).thenReturn(java.util.Map.of("results", List.of()));
        assertThatThrownBy(() -> screening.suspicious(List.of("c"))).isInstanceOf(IllegalStateException.class);
        when(gateway.screenPrompts(List.of("d"))).thenReturn(java.util.Map.of("results", "x"));
        assertThatThrownBy(() -> screening.suspicious(List.of("d"))).isInstanceOf(IllegalStateException.class);
        when(gateway.screenPrompts(List.of("e"))).thenReturn(java.util.Map.of("results",
                List.of(java.util.Map.of("suspicious", "oui"))));
        assertThatThrownBy(() -> screening.suspicious(List.of("e"))).isInstanceOf(IllegalStateException.class);
        when(gateway.screenPrompts(List.of("f"))).thenReturn(java.util.Map.of("results", List.of("x")));
        assertThatThrownBy(() -> screening.suspicious(List.of("f"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void the_write_transaction_commits_the_work_or_rolls_it_back() {
        org.springframework.transaction.PlatformTransactionManager manager =
                mock(org.springframework.transaction.PlatformTransactionManager.class);
        org.springframework.transaction.TransactionStatus status =
                mock(org.springframework.transaction.TransactionStatus.class);
        when(manager.getTransaction(any())).thenReturn(status);
        ProcedureContextAdapters.Transactions tx = new ProcedureContextAdapters.Transactions(manager);

        assertThat(tx.write(() -> "écrit")).isEqualTo("écrit");
        verify(manager).commit(status);

        assertThatThrownBy(() -> tx.write(() -> {
            throw new IllegalStateException("refus");
        })).isInstanceOf(IllegalStateException.class);
        verify(manager).rollback(status);
    }

    @Test
    void the_adopted_norms_are_sorted_and_distinct() {
        TenantStandardCodesProvider provider = mock(TenantStandardCodesProvider.class);
        when(provider.findAdoptedStandardCodes()).thenReturn(List.of("ISO_9001", "ISO_14001", "ISO_9001"));
        assertThat(new ProcedureContextAdapters.Norms(provider).adoptedStandardCodes())
                .containsExactly("ISO_14001", "ISO_9001");
    }
}
