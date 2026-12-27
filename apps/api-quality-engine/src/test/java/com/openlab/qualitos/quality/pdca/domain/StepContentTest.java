package com.openlab.qualitos.quality.pdca.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** La saisie d'une étape selon sa phase, et ce que la mesure dit de la cible. */
class StepContentTest {

    private static final Instant OPENED = Instant.parse("2026-12-01T08:00:00Z");
    private static final Instant LATER = Instant.parse("2026-12-20T09:30:00Z");
    private static final UUID PERSON = UUID.randomUUID();
    private static final LocalDate DAY = LocalDate.of(2027, 1, 15);

    private static final StepContent PLAN =
            new StepContent("Pièce bridée à l'envers", "À confirmer", null, null, null, null, null, null, null, null);
    private static final StepContent DO =
            new StepContent(null, null, "Détrompeur posé", DAY, null, null, null, null, null, null);
    private static final StepContent CHECK = measures("1.4", "1.0", "1.0");
    private static final StepContent ACT = new StepContent(null, null, null, null, null, null, null, null,
            ActDecision.STANDARDIZE, "Former les régleurs");

    private static StepContent measures(String baseline, String target, String measured) {
        return new StepContent(null, "Six semaines", null, null, number(baseline), number(target), number(measured),
                "%", null, null);
    }

    private static BigDecimal number(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    private static PdcaStep step(PdcaPhase phase, StepContent content) {
        return PdcaStep.rehydrate(UUID.randomUUID(), new PdcaStep.Draft(phase, "Étape", "Description",
                StepStatus.IN_PROGRESS, PERSON, DAY), content, OPENED, OPENED);
    }

    private static PdcaCycle cycle(PdcaStatus status, PdcaStep step) {
        return PdcaCycle.rehydrate(UUID.randomUUID(), UUID.randomUUID(), "Rebuts", null, status, PERSON,
                OPENED, OPENED, null, List.of(step));
    }

    private static PdcaStep.Edit edit(StepContent content) {
        return new PdcaStep.Edit(null, StepStatus.DONE, PERSON, DAY, content);
    }

    @ParameterizedTest(name = "départ {0}, cible {1}, mesurée {2} : {3}")
    @CsvSource({
            "1.4, 1.0, 1.0, REACHED",
            "1.4, 1.0, 0.9, REACHED",
            "1.4, 1.0, 1.1, NOT_REACHED",
            "80, 90, 90, REACHED",
            "80, 90, 95, REACHED",
            "80, 90, 89, NOT_REACHED",
            "5, 5, 5, REACHED",
            "5, 5.0000, 5.00, REACHED",
            "5, 5, 4, NOT_REACHED",
            "5, 5, 6, NOT_REACHED",
            "-3, 0, -1, NOT_REACHED",
            ", 1.0, 1.0, PENDING",
            "1.4, , 1.0, PENDING",
            "1.4, 1.0, , PENDING"
    })
    void le_resultat_suit_le_sens_du_depart_vers_la_cible(String baseline, String target, String measured,
                                                          MeasureResult expected) {
        assertThat(step(PdcaPhase.CHECK, measures(baseline, target, measured)).getResult()).isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(value = PdcaPhase.class, names = "CHECK", mode = EnumSource.Mode.EXCLUDE)
    void seule_une_etape_CHECK_porte_un_resultat(PdcaPhase phase) {
        assertThat(step(phase, StepContent.EMPTY).getResult()).isNull();
    }

    @Test
    void chaque_phase_accepte_ses_champs() {
        for (PdcaPhase phase : PdcaPhase.values()) {
            StepContent content = switch (phase) {
                case PLAN -> PLAN;
                case DO -> DO;
                case CHECK -> CHECK;
                case ACT -> ACT;
            };
            PdcaStep s = step(phase, StepContent.EMPTY);

            cycle(PdcaStatus.PLAN, s).editStep(s.getId(), edit(content), LATER);

            assertThat(s.getContent()).isEqualTo(content);
            assertThat(s.getStatus()).isEqualTo(StepStatus.DONE);
            assertThat(s.getUpdatedAt()).isEqualTo(LATER);
        }
    }

    @Test
    void un_champ_d_une_autre_phase_est_refuse_et_rien_ne_change() {
        PdcaStep s = step(PdcaPhase.DO, DO);
        PdcaCycle c = cycle(PdcaStatus.DO, s);

        assertThatThrownBy(() -> c.editStep(s.getId(), edit(PLAN), LATER))
                .isInstanceOf(PdcaStepContentException.class)
                .hasMessage("Field 'mainCause' does not belong to a DO step");
        assertThatThrownBy(() -> c.editStep(s.getId(), edit(CHECK), LATER))
                .isInstanceOf(PdcaStepContentException.class);
        assertThatThrownBy(() -> c.editStep(s.getId(), edit(ACT), LATER))
                .isInstanceOf(PdcaStepContentException.class);
        assertThat(s.getContent()).isEqualTo(DO);
        assertThat(s.getStatus()).isEqualTo(StepStatus.IN_PROGRESS);
    }

    @Test
    void la_phase_d_une_etape_ne_change_pas() {
        PdcaStep s = step(PdcaPhase.DO, DO);
        PdcaCycle c = cycle(PdcaStatus.DO, s);

        assertThatThrownBy(() -> c.editStep(s.getId(), new PdcaStep.Edit(PdcaPhase.ACT, StepStatus.DONE, null, null,
                StepContent.EMPTY), LATER))
                .isInstanceOf(PdcaStepContentException.class).hasMessageContaining("phase");
        c.editStep(s.getId(), new PdcaStep.Edit(PdcaPhase.DO, StepStatus.DONE, null, null, DO), LATER);
        assertThat(s.getPhase()).isEqualTo(PdcaPhase.DO);
    }

    @Test
    void enregistrer_sans_un_champ_l_efface_mais_garde_titre_et_description() {
        PdcaStep s = step(PdcaPhase.PLAN, PLAN);

        cycle(PdcaStatus.PLAN, s).editStep(s.getId(),
                new PdcaStep.Edit(null, StepStatus.PENDING, null, null, StepContent.EMPTY), LATER);

        assertThat(s.getAssigneeId()).isNull();
        assertThat(s.getDueDate()).isNull();
        assertThat(s.getContent()).isEqualTo(StepContent.EMPTY);
        assertThat(s.getTitle()).isEqualTo("Étape");
        assertThat(s.getDescription()).isEqualTo("Description");
    }

    @Test
    void le_statut_est_obligatoire() {
        PdcaStep s = step(PdcaPhase.PLAN, PLAN);

        assertThatThrownBy(() -> cycle(PdcaStatus.PLAN, s).editStep(s.getId(),
                new PdcaStep.Edit(null, null, null, null, PLAN), LATER))
                .isInstanceOf(PdcaStepContentException.class).hasMessageContaining("status");
    }

    @ParameterizedTest
    @EnumSource(value = PdcaStatus.class, names = {"COMPLETED", "CANCELLED"})
    void un_cycle_clos_refuse_la_saisie(PdcaStatus status) {
        PdcaStep s = step(PdcaPhase.PLAN, PLAN);

        assertThatThrownBy(() -> cycle(status, s).editStep(s.getId(), edit(StepContent.EMPTY), LATER))
                .isInstanceOf(PdcaStateException.class).hasMessageContaining(status.name());
        assertThat(s.getContent()).isEqualTo(PLAN);
    }

    @Test
    void une_modification_partielle_laisse_la_saisie_de_phase() {
        PdcaStep s = step(PdcaPhase.PLAN, PLAN);

        s.patch(new PdcaStep.Patch("Titre", null, null, null, null), LATER);

        assertThat(s.getContent()).isEqualTo(PLAN);
    }

    @Test
    void un_texte_vide_vaut_non_renseigne() {
        assertThat(new StepContent(" ", "", "\n", null, null, null, null, " ", null, "\t"))
                .isEqualTo(StepContent.EMPTY);
    }

    @Test
    void les_textes_et_l_unite_ont_un_plafond() {
        String max = "a".repeat(4000);
        assertThat(new StepContent(max, max, max, null, null, null, null, "u".repeat(20), null, max).mainCause())
                .hasSize(4000);
        assertThatThrownBy(() -> new StepContent(max + "a", null, null, null, null, null, null, null, null, null))
                .isInstanceOf(PdcaStepContentException.class).hasMessageContaining("mainCause").hasMessageContaining("4000");
        assertThatThrownBy(() -> new StepContent(null, null, null, null, null, null, null, "u".repeat(21), null, null))
                .isInstanceOf(PdcaStepContentException.class).hasMessageContaining("measureUnit").hasMessageContaining("20");
    }

    @Test
    void une_mesure_que_la_base_arrondirait_est_refusee() {
        assertThat(measures("99999999999999.9999", "1.50000", "1E+3").targetValue()).isEqualByComparingTo("1.5");
        for (String value : List.of("1.00001", "100000000000000", "1E+20")) {
            assertThatThrownBy(() -> measures(value, null, null)).describedAs(value)
                    .isInstanceOf(PdcaStepContentException.class).hasMessageContaining("baselineValue");
        }
    }
}
