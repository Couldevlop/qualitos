package com.openlab.qualitos.quality.procedure.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.CREATOR;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.NOW;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.OTHER;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.PILOT;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.TENANT;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les règles de la maquette, portées par l'agrégat : testées sans Spring. */
class ProcedureTest {

    private static final Instant LATER = NOW.plusSeconds(60);

    @Test
    void a_first_draft_is_version_0_1_with_the_pilot_as_first_signatory() {
        Procedure p = ProcedureSamples.draft();

        assertThat(p.version()).isEqualTo("0.1");
        assertThat(p.status()).isEqualTo(ProcedureStatus.BROUILLON);
        assertThat(p.organisation()).isEqualTo("ACME");
        assertThat(p.dateApplication()).isEqualTo(Procedure.DEFAULT_DATE);
        assertThat(p.signatories()).singleElement().satisfies(s -> {
            assertThat(s.pilot()).isTrue();
            assertThat(s.required()).isTrue();
            assertThat(s.function().label()).isEqualTo("Responsable qualité");
        });
        assertThat(p.revisions()).singleElement().satisfies(r -> {
            assertThat(r.nature()).isEqualTo("Création (brouillon généré par l’IA)");
            assertThat(r.auteur()).isEqualTo("Claire Martin");
        });
        assertThat(p.journal()).extracting(JournalEntry::message).containsExactly("Brouillon généré par l’IA.");
        assertThat(p.contentHash()).hasSize(64).isEqualTo(ContentFingerprint.of(p.titre(), p.sections()));
        assertThat(p.notes()).containsExactly("À confirmer");
        assertThat(p.sources()).hasSize(1);
        assertThat(p.approved()).isFalse();
        assertThat(p.createdBy()).isEqualTo(CREATOR);
        assertThat(p.createdAt()).isEqualTo(NOW);
        assertThat(p.updatedAt()).isEqualTo(NOW);
        assertThat(p.lockVersion()).isZero();
        assertThat(p.tenantId()).isEqualTo(TENANT);
        assertThat(p.mode()).isEqualTo(GenerationMode.AI);
        assertThat(p.criteria().category().code()).isEqualTo("QUA");
    }

    @Test
    void a_local_draft_says_so_and_an_empty_title_or_organisation_falls_back() {
        ProcedureCriteria noOrg = ProcedureCriteria.fromCodes("", null, null, null, "RESP_QUALITE", "QUA", "QUA-2",
                "SUPPORT", "SYNTHETIQUE", "TOUS", null, null);
        Procedure p = Procedure.draft(UUID.randomUUID(), TENANT, "PR-QUA-002", "  ", GenerationMode.LOCAL, noOrg,
                ProcedureSamples.sections(), null, null, CREATOR, " ", NOW, TODAY);

        assertThat(p.titre()).isEqualTo("Actions correctives et préventives");
        assertThat(p.organisation()).isEqualTo(Procedure.DEFAULT_ORGANISATION);
        assertThat(p.revisions().get(0).nature()).isEqualTo("Création (modèle local)");
        assertThat(p.revisions().get(0).auteur()).isEqualTo("—");
        assertThat(p.journal().get(0).message()).isEqualTo("Brouillon créé à partir du modèle local.");
        assertThat(p.journal().get(0).actorName()).isEqualTo("—");
    }

    @Test
    void a_draft_without_steps_or_without_history_and_approval_is_refused() {
        List<ProcedureSection> noSteps = new ArrayList<>(ProcedureSamples.sections());
        noSteps.removeIf(s -> s.type() == SectionType.STEPS);
        assertThatThrownBy(() -> Procedure.draft(UUID.randomUUID(), TENANT, "C", "T", GenerationMode.AI,
                ProcedureSamples.criteria(), noSteps, List.of(), List.of(), CREATOR, "x", NOW, TODAY))
                .isInstanceOf(ProcedureValidationException.class).hasMessage("Aucune étape reçue.");

        List<ProcedureSection> noHist = new ArrayList<>(ProcedureSamples.sections());
        noHist.removeIf(s -> s.type() == SectionType.HIST);
        assertThatThrownBy(() -> Procedure.draft(UUID.randomUUID(), TENANT, "C", "T", GenerationMode.AI,
                ProcedureSamples.criteria(), noHist, List.of(), List.of(), CREATOR, "x", NOW, TODAY))
                .isInstanceOf(ProcedureValidationException.class);
    }

    @Test
    void the_structure_is_checked_on_every_content_change() {
        Procedure p = ProcedureSamples.draft();
        List<ProcedureSection> twice = new ArrayList<>(p.sections());
        twice.add(twice.get(0));
        assertThatThrownBy(() -> p.replaceContent("T", "O", "C", "D", twice, null, "x", NOW, TODAY))
                .hasMessageContaining("double");
        List<ProcedureSection> noSig = new ArrayList<>(p.sections());
        noSig.removeIf(s -> s.type() == SectionType.SIG);
        assertThatThrownBy(() -> p.replaceContent("T", "O", "C", "D", noSig, null, "x", NOW, TODAY))
                .hasMessageContaining("approbation");
        assertThatThrownBy(() -> p.replaceContent("T", "O", "C", "D", List.of(), null, "x", NOW, TODAY))
                .isInstanceOf(ProcedureValidationException.class);
        assertThatThrownBy(() -> p.replaceContent("T", "O", "C", "D", null, null, "x", NOW, TODAY))
                .isInstanceOf(ProcedureValidationException.class);
        List<ProcedureSection> tooMany = new ArrayList<>(p.sections());
        for (int i = 0; tooMany.size() <= Procedure.MAX_SECTIONS; i++) {
            tooMany.add(ProcedureSection.text("x" + i, "X", List.of()));
        }
        assertThatThrownBy(() -> p.replaceContent("T", "O", "C", "D", tooMany, null, "x", NOW, TODAY))
                .isInstanceOf(ProcedureValidationException.class);
        assertThatThrownBy(() -> p.replaceContent("t".repeat(Procedure.TITRE_MAX + 1), "O", "C", "D",
                p.sections(), null, "x", NOW, TODAY)).hasMessageContaining("titre : 255");
        assertThat(p.replaceContent("t".repeat(Procedure.TITRE_MAX), "O", "C", "D", p.sections(), null, "x", NOW,
                TODAY)).isTrue();
        assertThatThrownBy(() -> p.replaceContent(" ", "O", "C", "D", p.sections(), null, "x", NOW, TODAY))
                .hasMessage("Le titre et le code ne peuvent pas être vides.");
        assertThatThrownBy(() -> p.replaceContent("T", "O", "", "D", p.sections(), null, "x", NOW, TODAY))
                .hasMessage("Le titre et le code ne peuvent pas être vides.");
    }

    @Test
    void an_unchanged_content_writes_nothing() {
        Procedure p = ProcedureSamples.draft();
        boolean changed = p.replaceContent(p.titre(), p.organisation(), p.code(), p.dateApplication(), p.sections(),
                "rien", "Claire Martin", LATER, TODAY);

        assertThat(changed).isFalse();
        assertThat(p.journal()).hasSize(1);
        assertThat(p.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void a_change_on_a_draft_is_journaled_and_rehashes() {
        Procedure p = ProcedureSamples.draft();
        String before = p.contentHash();
        List<ProcedureSection> s = new ArrayList<>(p.sections());
        s.set(0, ProcedureSection.text("objet", "Objet", List.of("Autre texte")));

        assertThat(p.replaceContent("Titre", "Org", "PR-QUA-009", "01/01/2027", s, null, "Claire", LATER, TODAY))
                .isTrue();
        assertThat(p.journal().get(0).message()).isEqualTo("Modification : texte modifié");
        assertThat(p.contentHash()).isNotEqualTo(before);
        assertThat(p.code()).isEqualTo("PR-QUA-009");
        assertThat(p.dateApplication()).isEqualTo("01/01/2027");
        assertThat(p.updatedAt()).isEqualTo(LATER);

        p.replaceContent("Titre 2", "Org", "PR-QUA-009", "01/01/2027", s, "section supprimée : X", "Claire",
                LATER, TODAY);
        assertThat(p.journal().get(0).message()).isEqualTo("Modification : section supprimée : X");
    }

    @Test
    void a_change_after_validation_withdraws_validation_and_signatures() {
        Procedure p = ProcedureSamples.inSignature(false);
        assertThat(p.status()).isEqualTo(ProcedureStatus.SIGNATURE);

        p.replaceContent("Nouveau titre", p.organisation(), p.code(), p.dateApplication(), p.sections(), null,
                "Claire", LATER, TODAY);

        assertThat(p.status()).isEqualTo(ProcedureStatus.BROUILLON);
        assertThat(p.version()).isEqualTo("0.1");
        assertThat(p.signatories()).allMatch(s -> s.status() == SignatoryStatus.DRAFT);
        assertThat(p.journal().get(0).message())
                .isEqualTo("Contenu modifié (texte modifié) : validation et signatures invalidées.");
    }

    @Test
    void the_pilot_alone_approves_into_the_next_major_and_a_later_change_opens_the_next_minor() {
        Procedure p = ProcedureSamples.inSignature(false);
        UUID pilotRow = p.pilot().id();

        boolean approved = p.sign(pilotRow, PILOT, " paul pilote ", true, p.contentHash(), LATER, TODAY);

        assertThat(approved).isTrue();
        assertThat(p.status()).isEqualTo(ProcedureStatus.APPROUVE);
        assertThat(p.approved()).isTrue();
        assertThat(p.version()).isEqualTo("1.0");
        assertThat(p.revisions()).last().satisfies(r -> {
            assertThat(r.nature()).isEqualTo("Approbation");
            assertThat(r.auteur()).isEqualTo("Paul Pilote");
        });
        assertThat(p.pilot().signedAt()).isEqualTo(LATER);
        assertThat(p.pilot().hash()).isEqualTo(p.contentHash());
        assertThat(p.journal().get(0).message()).isEqualTo("Procédure approuvée : version 1.0.");

        p.recordSeal("sig", "tx-1");
        assertThat(p.sealSignature()).isEqualTo("sig");
        assertThat(p.anchorTxRef()).isEqualTo("tx-1");
        assertThat(p.sealedHash()).isEqualTo(p.contentHash());

        p.replaceContent("Titre révisé", p.organisation(), p.code(), p.dateApplication(), p.sections(), null,
                "Claire", LATER, TODAY);
        assertThat(p.version()).isEqualTo("1.1");
        assertThat(p.status()).isEqualTo(ProcedureStatus.BROUILLON);
        assertThat(p.revisions()).last().extracting(Revision::nature)
                .isEqualTo("Modification après approbation (brouillon)");
    }

    @Test
    void a_required_signatory_holds_the_approval_until_signing() {
        Procedure p = ProcedureSamples.inSignature(true);
        Signatory other = p.signatories().get(1);

        assertThat(p.sign(p.pilot().id(), PILOT, "Paul Pilote", true, p.contentHash(), LATER, TODAY)).isFalse();
        assertThat(p.status()).isEqualTo(ProcedureStatus.SIGNATURE);
        assertThat(p.sign(other.id(), OTHER, "Odile Autre", true, p.contentHash(), LATER, TODAY)).isTrue();
        assertThat(p.version()).isEqualTo("1.0");
    }

    @Test
    void only_the_designated_account_signs_its_row_on_the_text_it_read() {
        Procedure p = ProcedureSamples.inSignature(true);
        UUID pilotRow = p.pilot().id();

        assertThatThrownBy(() -> p.sign(pilotRow, OTHER, "Paul Pilote", true, p.contentHash(), LATER, TODAY))
                .isInstanceOf(ProcedureSignatureForbiddenException.class);
        assertThatThrownBy(() -> p.sign(pilotRow, PILOT, "Quelqu'un", true, p.contentHash(), LATER, TODAY))
                .isInstanceOf(ProcedureValidationException.class);
        assertThatThrownBy(() -> p.sign(pilotRow, PILOT, null, true, p.contentHash(), LATER, TODAY))
                .isInstanceOf(ProcedureValidationException.class);
        assertThatThrownBy(() -> p.sign(pilotRow, PILOT, "Paul Pilote", false, p.contentHash(), LATER, TODAY))
                .isInstanceOf(ProcedureValidationException.class);
        assertThatThrownBy(() -> p.sign(pilotRow, PILOT, "Paul Pilote", true, "autre", LATER, TODAY))
                .isInstanceOf(ProcedureStaleContentException.class);
        assertThatThrownBy(() -> p.sign(pilotRow, PILOT, "Paul Pilote", true, null, LATER, TODAY))
                .isInstanceOf(ProcedureStaleContentException.class);
        assertThatThrownBy(() -> p.sign(UUID.randomUUID(), PILOT, "Paul Pilote", true, p.contentHash(), LATER,
                TODAY)).hasMessage("Signataire introuvable.");

        p.sign(pilotRow, PILOT, "Paul Pilote", true, p.contentHash(), LATER, TODAY);
        assertThatThrownBy(() -> p.sign(pilotRow, PILOT, "Paul Pilote", true, p.contentHash(), LATER, TODAY))
                .isInstanceOf(ProcedureStateException.class);
    }

    @Test
    void signatures_are_requested_only_on_a_validated_draft_with_everyone_chosen() {
        Procedure p = ProcedureSamples.draft();
        assertThatThrownBy(() -> p.requestSignatures("x", NOW)).isInstanceOf(ProcedureStateException.class)
                .hasMessage("Validez d’abord le brouillon pour pouvoir demander les signatures.");

        p.validate("x", NOW);
        assertThatThrownBy(() -> p.requestSignatures("x", NOW)).isInstanceOf(ProcedureValidationException.class);

        p.replaceSignatories(List.of(new Procedure.SignatoryDraft(null, PILOT, "Paul", "", null, true)), NOW);
        p.requestSignatures("x", NOW);
        assertThat(p.status()).isEqualTo(ProcedureStatus.SIGNATURE);
        assertThat(p.journal().get(0).message()).isEqualTo("Signatures demandées à 1 signataire(s).");
    }

    @Test
    void validation_is_for_a_draft_only_and_a_modification_request_resets() {
        Procedure p = ProcedureSamples.inSignature(false);
        assertThatThrownBy(() -> p.validate("x", NOW)).isInstanceOf(ProcedureStateException.class);
        assertThatThrownBy(() -> p.requestModification("  ", "x", NOW, TODAY)).isInstanceOf(ProcedureValidationException.class);

        p.requestModification("Ajouter le délai", "Relecteur", LATER, TODAY);

        assertThat(p.status()).isEqualTo(ProcedureStatus.MODIF);
        assertThat(p.signatories()).allMatch(s -> s.status() == SignatoryStatus.DRAFT && s.signedAt() == null);
        assertThat(p.journal().get(0).message()).isEqualTo("Demande de modification : Ajouter le délai");
        p.validate("x", LATER);
        assertThat(p.status()).isEqualTo(ProcedureStatus.VALIDE);
    }

    @Test
    void a_modification_request_on_an_approved_procedure_opens_the_next_minor_and_keeps_the_approval() {
        Procedure p = ProcedureSamples.inSignature(false);
        p.sign(p.pilot().id(), PILOT, "Paul Pilote", true, p.contentHash(), LATER, TODAY);
        p.recordSeal("sig", "tx-1");
        String approvedHash = p.contentHash();

        p.requestModification("Revoir le délai", "Relecteur", LATER, TODAY);

        assertThat(p.status()).isEqualTo(ProcedureStatus.MODIF);
        assertThat(p.version()).isEqualTo("1.1");
        assertThat(p.revisions()).extracting(Revision::version, Revision::nature).containsSubsequence(
                org.assertj.core.groups.Tuple.tuple("1.0", "Approbation"),
                org.assertj.core.groups.Tuple.tuple("1.1", "Modification après approbation (brouillon)"));
        assertThat(p.sealedHash()).isEqualTo(approvedHash);
        assertThat(p.sealSignature()).isEqualTo("sig");
        assertThat(p.anchorTxRef()).isEqualTo("tx-1");
        assertThat(p.approved()).isFalse();
        assertThatThrownBy(() -> p.recordSeal("autre", "tx-2")).isInstanceOf(ProcedureStateException.class);

        // Une nouvelle approbation porte la version majeure suivante, jamais à nouveau 1.0.
        p.validate("x", LATER);
        p.requestSignatures("x", LATER);
        assertThat(p.sign(p.pilot().id(), PILOT, "Paul Pilote", true, p.contentHash(), LATER, TODAY)).isTrue();
        assertThat(p.version()).isEqualTo("2.0");
    }

    @Test
    void signatory_rows_keep_the_pilot_first_and_freeze_requested_rows() {
        Procedure p = ProcedureSamples.inSignature(true);
        Signatory other = p.signatories().get(1);

        p.requestModification("x", "x", NOW, TODAY);
        p.validate("x", NOW);
        p.replaceSignatories(List.of(
                new Procedure.SignatoryDraft(null, PILOT, "Paul Pilote", "", null, true),
                new Procedure.SignatoryDraft(other.id(), OTHER, "Odile", "o@acme.test",
                        ProcedureCatalog.signatoryFunction("AUTRE").orElseThrow(), false),
                new Procedure.SignatoryDraft(null, null, "", "",
                        ProcedureCatalog.signatoryFunction("REP_DIRECTION").orElseThrow(), false)), NOW);

        assertThat(p.signatories()).hasSize(3);
        assertThat(p.signatories().get(1).required()).isFalse();
        assertThat(p.signatories().get(1).function().code()).isEqualTo("AUTRE");
        assertThat(p.signatories().get(2).accountId()).isNull();

        p.replaceSignatories(List.of(new Procedure.SignatoryDraft(null, PILOT, "Paul Pilote", "", null, true)), NOW);
        assertThat(p.signatories()).hasSize(1);
    }

    @Test
    void signatory_rows_are_checked() {
        Procedure p = ProcedureSamples.draft();
        assertThatThrownBy(() -> p.replaceSignatories(List.of(), NOW))
                .hasMessage("Le pilote est un signataire obligatoire.");
        assertThatThrownBy(() -> p.replaceSignatories(null, NOW)).isInstanceOf(ProcedureValidationException.class);
        assertThatThrownBy(() -> p.replaceSignatories(List.of(
                new Procedure.SignatoryDraft(null, PILOT, "P", "", null, true),
                new Procedure.SignatoryDraft(null, OTHER, "O", "", null, false)), NOW))
                .hasMessage("Fonction du signataire inconnue.");
        assertThatThrownBy(() -> p.replaceSignatories(List.of(
                new Procedure.SignatoryDraft(null, PILOT, "P", "", null, true),
                new Procedure.SignatoryDraft(null, PILOT, "P", "",
                        ProcedureCatalog.signatoryFunction("AUTRE").orElseThrow(), false)), NOW))
                .hasMessage("Une même personne ne signe qu'une fois.");
        List<Procedure.SignatoryDraft> many = new ArrayList<>();
        for (int i = 0; i <= Procedure.MAX_SIGNATORIES; i++) {
            many.add(new Procedure.SignatoryDraft(null, null, "", "", null, false));
        }
        assertThatThrownBy(() -> p.replaceSignatories(many, NOW)).isInstanceOf(ProcedureValidationException.class);
    }

    @Test
    void signatory_rows_are_frozen_once_signatures_are_requested_and_after_approval() {
        Procedure p = ProcedureSamples.inSignature(true);
        Signatory other = p.signatories().get(1);
        List<Procedure.SignatoryDraft> lines = List.of(
                new Procedure.SignatoryDraft(null, PILOT, "Paul Pilote", "", null, true),
                new Procedure.SignatoryDraft(other.id(), OTHER, "Odile Autre", "",
                        ProcedureCatalog.signatoryFunction("AUTRE").orElseThrow(), false),
                new Procedure.SignatoryDraft(null, CREATOR, "Claire", "",
                        ProcedureCatalog.signatoryFunction("AUTRE").orElseThrow(), false));

        assertThatThrownBy(() -> p.replaceSignatories(lines, LATER))
                .isInstanceOf(ProcedureStateException.class)
                .hasMessage("Les signataires ne changent plus une fois les signatures demandées : "
                        + "demandez une modification.");

        p.sign(p.pilot().id(), PILOT, "Paul Pilote", true, p.contentHash(), LATER, TODAY);
        p.sign(other.id(), OTHER, "Odile Autre", true, p.contentHash(), LATER, TODAY);
        assertThat(p.status()).isEqualTo(ProcedureStatus.APPROUVE);
        assertThatThrownBy(() -> p.replaceSignatories(lines, LATER)).isInstanceOf(ProcedureStateException.class);
        assertThat(p.signatories()).hasSize(2);
        assertThat(p.updatedAt()).isEqualTo(LATER);
    }

    @Test
    void sections_are_rewritten_in_place_and_added_before_the_history() {
        Procedure p = ProcedureSamples.draft();
        ProcedureSection rewritten = ProcedureSection.text("ignore", "Objet revu", List.of("Nouveau"));

        p.replaceSection("objet", rewritten, "simplifie", "Claire", LATER, TODAY);
        assertThat(p.section("objet")).get().extracting(ProcedureSection::titre).isEqualTo("Objet revu");
        assertThat(p.journal().get(0).message())
                .isEqualTo("Modification : section « Objet revu » modifiée par l’IA : simplifie");

        assertThatThrownBy(() -> p.replaceSection("org", rewritten, "x", "c", NOW, TODAY))
                .isInstanceOf(ProcedureStateException.class);
        assertThatThrownBy(() -> p.replaceSection("references", rewritten, "x", "c", NOW, TODAY))
                .isInstanceOf(ProcedureValidationException.class);
        assertThatThrownBy(() -> p.replaceSection("absente", rewritten, "x", "c", NOW, TODAY))
                .hasMessage("Section introuvable : absente");

        p.addSection(ProcedureSection.text("s1", "Glossaire", List.of("À compléter.")), "Claire", LATER, TODAY);
        List<ProcedureSection> s = p.sections();
        assertThat(s.get(s.size() - 3).id()).isEqualTo("s1");
        assertThat(p.journal().get(0).message()).isEqualTo("Modification : section ajoutée : Glossaire");

        assertThatThrownBy(() -> p.addSection(ProcedureSection.text("s1", "X", List.of()), "c", NOW, TODAY))
                .hasMessage("Identifiant de section déjà utilisé.");
        assertThatThrownBy(() -> p.addSection(ProcedureSection.computed("h2", "H", SectionType.HIST), "c", NOW,
                TODAY)).isInstanceOf(ProcedureValidationException.class);
        assertThatThrownBy(() -> p.addSection(ProcedureSection.computed("o2", "O", SectionType.ORG), "c", NOW,
                TODAY)).isInstanceOf(ProcedureValidationException.class);
        for (int i = p.sections().size(); i < Procedure.MAX_SECTIONS; i++) {
            p.addSection(ProcedureSection.text("x" + i, "X", List.of()), "c", NOW, TODAY);
        }
        assertThatThrownBy(() -> p.addSection(ProcedureSection.text("trop", "X", List.of()), "c", NOW, TODAY))
                .hasMessageContaining("Trop de sections");
    }

    @Test
    void a_section_added_to_a_document_without_history_goes_last() {
        Procedure p = ProcedureSamples.draft();
        // État repris de la base tel quel : aucune règle rejouée à la réhydratation.
        List<ProcedureSection> noHist = new ArrayList<>(p.sections());
        noHist.removeIf(s -> s.type() == SectionType.HIST);
        Procedure loaded = new Procedure(p.id(), TENANT, p.code(), p.titre(), p.organisation(), p.dateApplication(),
                p.version(), p.status(), p.mode(), p.criteria(), noHist, p.notes(), p.sources(), p.revisions(),
                p.signatories(), p.journal(), p.contentHash(), null, null, null, null, null, null, CREATOR, NOW, NOW,
                3L);

        loaded.addSection(ProcedureSection.text("fin", "Fin", List.of()), "c", NOW, TODAY);
        assertThat(loaded.sections()).last().extracting(ProcedureSection::id).isEqualTo("fin");
        assertThat(loaded.lockVersion()).isEqualTo(3L);
    }

    @Test
    void sealing_and_publishing_follow_the_approval() {
        Procedure p = ProcedureSamples.inSignature(false);
        assertThatThrownBy(() -> p.recordSeal("s", "t")).isInstanceOf(ProcedureStateException.class);
        assertThatThrownBy(p::checkPublishable).isInstanceOf(ProcedureStateException.class);

        p.sign(p.pilot().id(), PILOT, "Paul Pilote", true, p.contentHash(), LATER, TODAY);
        UUID doc = UUID.randomUUID();
        p.markPublished(doc, "PR-QUA-001", "Claire", LATER);
        assertThat(p.gedDocumentId()).isEqualTo(doc);
        assertThat(p.gedDocumentCode()).isEqualTo("PR-QUA-001");
        assertThat(p.gedPublishedVersion()).isEqualTo("1.0");
        assertThat(p.journal().get(0).message())
                .isEqualTo("Processus créé dans la GED : PR-QUA-001 (version 1.0).");
        assertThatThrownBy(p::checkPublishable).hasMessage("Cette version est déjà versée dans la GED.");
    }

    @Test
    void a_copy_read_before_the_last_save_is_stale() {
        Procedure p = ProcedureSamples.draft();
        p.checkUnchangedSince(0L);
        Procedure saved = new Procedure(p.id(), TENANT, p.code(), p.titre(), p.organisation(), p.dateApplication(),
                p.version(), p.status(), p.mode(), p.criteria(), p.sections(), p.notes(), p.sources(), p.revisions(),
                p.signatories(), p.journal(), p.contentHash(), null, null, null, null, null, null, CREATOR, NOW, NOW,
                3L);
        saved.checkUnchangedSince(3L);
        assertThatThrownBy(() -> saved.checkUnchangedSince(2L)).isInstanceOf(ProcedureStateException.class)
                .hasMessage(Procedure.STALE_COPY);
    }

    @Test
    void a_missing_pilot_is_an_inconsistent_state() {
        Procedure p = ProcedureSamples.draft();
        Procedure broken = new Procedure(p.id(), TENANT, p.code(), p.titre(), p.organisation(), p.dateApplication(),
                p.version(), p.status(), p.mode(), p.criteria(), p.sections(), p.notes(), p.sources(), p.revisions(),
                List.of(), p.journal(), p.contentHash(), null, null, null, null, null, null, CREATOR, NOW, NOW, 0L);
        assertThatThrownBy(broken::pilot).isInstanceOf(ProcedureStateException.class);
    }
}
