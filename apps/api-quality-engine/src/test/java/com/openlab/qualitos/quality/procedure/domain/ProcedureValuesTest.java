package com.openlab.qualitos.quality.procedure.domain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les objets de valeur : ce qu'ils acceptent, ce qu'ils nettoient, ce qu'ils refusent. */
class ProcedureValuesTest {

    @Test
    void a_section_is_cleaned_and_keeps_only_the_fields_of_its_nature() {
        ProcedureSection s = new ProcedureSection("a", " ", SectionType.TABLE, List.of("p"), List.of("i"),
                List.of("A", "B"), Arrays.asList(List.of("1"), null, List.of("1", "2", "3")), "D",
                List.of(), new Turtle(null, null, null, null, null));
        assertThat(s.titre()).isEqualTo("Section");
        assertThat(s.paras()).isEmpty();
        assertThat(s.items()).isEmpty();
        assertThat(s.rows()).containsExactly(List.of("1", ""), List.of("", ""), List.of("1", "2"));
        assertThat(s.declencheur()).isEmpty();
        assertThat(s.turtle()).isNull();

        ProcedureSection t = new ProcedureSection("b", "T", SectionType.TABLE, null, null, null, null, null, null,
                null);
        assertThat(t.rows()).isEmpty();
        ProcedureSection st = new ProcedureSection("c", "S", SectionType.STEPS, null, null, null, null, null, null,
                null);
        assertThat(st.steps()).isEmpty();
        assertThat(ProcedureSection.turtle("d", "T", null).turtle()).isEqualTo(Turtle.empty());
    }

    @Test
    void a_section_out_of_bounds_is_refused() {
        assertThatThrownBy(() -> ProcedureSection.text(null, "T", List.of()))
                .hasMessage("Identifiant de section invalide.");
        assertThatThrownBy(() -> ProcedureSection.text("a b", "T", List.of()))
                .isInstanceOf(ProcedureValidationException.class);
        assertThatThrownBy(() -> new ProcedureSection("a", "T", null, null, null, null, null, null, null, null))
                .hasMessage("Type de section manquant.");
        assertThatThrownBy(() -> ProcedureSection.table("a", "T", Collections.nCopies(13, "c"), List.of()))
                .hasMessageContaining("Trop de colonnes");
        assertThatThrownBy(() -> ProcedureSection.table("a", "T", List.of("c"),
                Collections.nCopies(ProcedureText.MAX_ITEMS + 1, List.of("x"))))
                .hasMessageContaining("Trop de lignes");
        ProcedureStep step = new ProcedureStep("A", "R", StepKind.ACTION, 0, "", "", "", "");
        assertThatThrownBy(() -> ProcedureSection.steps("a", "T", "D", Collections.nCopies(41, step)))
                .hasMessageContaining("Trop d'étapes");
        assertThatThrownBy(() -> ProcedureSection.list("a", "T",
                Collections.nCopies(ProcedureText.MAX_ITEMS + 1, "x"))).hasMessageContaining("Trop d'éléments");
        assertThatThrownBy(() -> ProcedureSection.text("a", "t".repeat(ProcedureText.TITLE + 1), List.of()))
                .hasMessageContaining("Texte trop long");
    }

    @Test
    void text_keeps_line_breaks_and_tabs_and_drops_other_controls() {
        assertThat(ProcedureText.clean(" a\tb\nc\u0007\r ", 10, "x")).isEqualTo("a\tb\nc");
        assertThat(ProcedureText.clean(null, 10, "x")).isEmpty();
    }

    @Test
    void a_step_without_kind_is_an_action_and_only_a_decision_loops_back() {
        ProcedureStep a = new ProcedureStep("A", "R", null, 3, null, null, null, null);
        assertThat(a.type()).isEqualTo(StepKind.ACTION);
        assertThat(a.non()).isZero();
        assertThat(new ProcedureStep("A", "R", StepKind.DECISION, -2, "", "", "", "").non()).isZero();
        assertThat(StepKind.fromJson("decision")).isEqualTo(StepKind.DECISION);
    }

    @Test
    void an_unknown_section_type_is_refused() {
        assertThatThrownBy(() -> SectionType.fromJson("video")).isInstanceOf(ProcedureValidationException.class);
    }

    @Test
    void the_criteria_take_only_codes_of_the_closed_lists() {
        ProcedureCriteria c = ProcedureCriteria.fromCodes("O", null, null, null, "RESP_QUALITE", "QUA", "QUA-1",
                "SUPPORT", "STANDARD", "TOUS", Arrays.asList("ISO_9001", "ISO_9001"), null, null);
        assertThat(c.referentials()).hasSize(1);
        assertThat(c.referentialsText()).isEqualTo(c.referentials().get(0).label());
        assertThat(c.contextText()).isEqualTo("aucun");
        assertThat(c.redacteurText()).isEqualTo("—");
        ProcedureCriteria none = ProcedureCriteria.fromCodes("O", null, null, null, "RESP_QUALITE", "QUA",
                "QUA-1", "SUPPORT", "STANDARD", "TOUS", null, "Deux sites", null);
        assertThat(none.referentialsText()).isEqualTo("aucun imposé");
        assertThat(none.contextText()).isEqualTo("Deux sites");

        List<String[]> bad = new ArrayList<>();
        bad.add(new String[]{"RESP_QUALITE", "XXX", "QUA-1", "SUPPORT", "STANDARD", "TOUS", "Catégorie"});
        bad.add(new String[]{"RESP_QUALITE", "QUA", "ACH-1", "SUPPORT", "STANDARD", "TOUS", "Catégorie"});
        bad.add(new String[]{"INCONNU", "QUA", "QUA-1", "SUPPORT", "STANDARD", "TOUS", "Fonction du pilote"});
        bad.add(new String[]{"RESP_QUALITE", "QUA", "QUA-1", "AUTRE", "STANDARD", "TOUS", "Type"});
        bad.add(new String[]{"RESP_QUALITE", "QUA", "QUA-1", "SUPPORT", "ENORME", "TOUS", "Niveau"});
        bad.add(new String[]{"RESP_QUALITE", "QUA", "QUA-1", "SUPPORT", "STANDARD", "LUNE", "Secteur"});
        for (String[] b : bad) {
            assertThatThrownBy(() -> ProcedureCriteria.fromCodes("O", null, null, null, b[0], b[1], b[2], b[3],
                    b[4], b[5], List.of(), null, null)).as(String.join(",", b))
                    .isInstanceOf(ProcedureValidationException.class).hasMessageStartingWith(b[6]);
        }
        assertThatThrownBy(() -> ProcedureCriteria.fromCodes("O", null, null, null, "RESP_QUALITE", "QUA", "QUA-1",
                "SUPPORT", "STANDARD", "TOUS", List.of("ISO_INCONNUE"), null, null)).hasMessage("Référentiel inconnu.");
        assertThatThrownBy(() -> new ProcedureCriteria("O", null, null, null, null, c.category(), c.subcategory(),
                c.type(), c.detail(), c.sector(), null, null, null)).isInstanceOf(ProcedureValidationException.class);
    }

    @Test
    void a_signatory_needs_an_identity_a_function_and_a_status() {
        ProcedureCatalog.Option f = ProcedureCatalog.signatoryFunction("AUTRE").orElseThrow();
        assertThatThrownBy(() -> new Signatory(null, null, "", "", f, false, false, SignatoryStatus.DRAFT, null,
                null)).hasMessage("Signataire incomplet.");
        assertThatThrownBy(() -> new Signatory(UUID.randomUUID(), null, "", "", null, false, false,
                SignatoryStatus.DRAFT, null, null)).isInstanceOf(ProcedureValidationException.class);
        assertThatThrownBy(() -> new Signatory(UUID.randomUUID(), null, "", "", f, false, false, null, null,
                null)).isInstanceOf(ProcedureValidationException.class);
        assertThat(new Signatory(UUID.randomUUID(), null, "", "", f, true, false, SignatoryStatus.DRAFT, null,
                null).required()).isTrue();
    }

    @Test
    void version_numbers_are_major_dot_minor() {
        assertThat(DocumentVersionNumber.nextMinor("1.0")).isEqualTo("1.1");
        assertThat(DocumentVersionNumber.nextMajor("1.3")).isEqualTo("2.0");
        assertThatThrownBy(() -> DocumentVersionNumber.nextMinor("v1")).isInstanceOf(ProcedureStateException.class);
        assertThatThrownBy(() -> DocumentVersionNumber.nextMajor(null)).isInstanceOf(ProcedureStateException.class);
    }

    @Test
    void the_fingerprint_follows_every_character_that_is_kept() {
        List<ProcedureSection> s = List.of(ProcedureSection.text("a", "Ti\"tre\\", List.of("l1\nl2\tfin")));
        String h = ContentFingerprint.of("T", s);
        assertThat(h).hasSize(64).isEqualTo(ContentFingerprint.of("T", s));
        assertThat(ContentFingerprint.of("T", List.of(ProcedureSection.text("a", "Ti\"tre\\",
                List.of("l1\nl2 fin"))))).isNotEqualTo(h);
        assertThat(ContentFingerprint.of("T2", s)).isNotEqualTo(h);
    }

    @Test
    void the_fingerprint_is_the_sha256_of_the_canonical_form_handed_to_the_ged() throws Exception {
        List<ProcedureSection> s = List.of(ProcedureSection.text("a", "Titre", List.of("l1")));
        String canonical = ContentFingerprint.canonical("T", s);
        assertThat(canonical).startsWith("{\"t\":\"T\",\"s\":[");
        byte[] d = java.security.MessageDigest.getInstance("SHA-256")
                .digest(canonical.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThat(ContentFingerprint.of("T", s)).isEqualTo(java.util.HexFormat.of().formatHex(d));
    }

    @Test
    void a_signature_request_needs_someone_left_to_ask() {
        Procedure p = ProcedureSamples.draft();
        p.validate("x", ProcedureSamples.NOW);
        p.replaceSignatories(List.of(new Procedure.SignatoryDraft(null, ProcedureSamples.PILOT, "Paul", "", null,
                true)), ProcedureSamples.NOW);
        p.requestSignatures("x", ProcedureSamples.NOW);
        p.requestModification("x", "x", ProcedureSamples.NOW, ProcedureSamples.TODAY);
        p.validate("x", ProcedureSamples.NOW);
        p.requestSignatures("x", ProcedureSamples.NOW);
        assertThat(p.status()).isEqualTo(ProcedureStatus.SIGNATURE);
    }
}
