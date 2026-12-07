package com.openlab.qualitos.quality.capa.recurrencemeasure.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La règle d'efficacité se teste en JUnit NU : aucun contexte Spring, aucune
 * base. C'est tout l'intérêt de l'avoir mise dans le domaine (§18.3 #7).
 *
 * <p>Les dates sont LITTÉRALES et jamais recalculées avec la règle testée : un
 * banc qui refait le calcul attendu avec la formule sous test passe toujours.
 */
class RecurrenceEvidenceTest {

    /** La CAPA a été clôturée le 30 juin 2026. */
    private static final Instant CLOTURE = Instant.parse("2026-06-30T10:00:00Z");

    @Test
    @DisplayName("sans récidive, les deux réponses restent ouvertes")
    void sansRecidive() {
        RecurrenceEvidence rien = RecurrenceEvidence.of(CLOTURE, List.of());

        assertThat(rien.allows(true)).isTrue();
        assertThat(rien.allows(false)).isTrue();
        assertThat(rien.imposedAnswer()).isEmpty();
        assertThat(rien.timings()).isEmpty();
    }

    @Test
    @DisplayName("une récidive née AVANT la clôture n'autorise que « oui »")
    void avantLaCloture() {
        RecurrenceEvidence avant = RecurrenceEvidence.of(CLOTURE,
                List.of(LocalDate.of(2026, 3, 17)));

        assertThat(avant.hasRecurrenceBeforeClosure()).isTrue();
        assertThat(avant.hasRecurrenceAfterClosure()).isFalse();
        assertThat(avant.allows(true)).isTrue();
        assertThat(avant.allows(false))
                .as("une piece faite avant la cloture ne met pas la CAPA en cause")
                .isFalse();
        assertThat(avant.imposedAnswer()).contains(true);
        assertThat(avant.timings()).containsExactly(RecurrenceTiming.BEFORE_CLOSURE);
    }

    @Test
    @DisplayName("une récidive née APRÈS la clôture n'autorise que « non »")
    void apresLaCloture() {
        RecurrenceEvidence apres = RecurrenceEvidence.of(CLOTURE,
                List.of(LocalDate.of(2026, 9, 2)));

        assertThat(apres.hasRecurrenceAfterClosure()).isTrue();
        assertThat(apres.allows(false)).isTrue();
        assertThat(apres.allows(true))
                .as("le probleme est revenu sur une production que la CAPA couvrait")
                .isFalse();
        assertThat(apres.imposedAnswer()).contains(false);
        assertThat(apres.timings()).containsExactly(RecurrenceTiming.AFTER_CLOSURE);
    }

    @Test
    @DisplayName("les deux à la fois : « après » l'emporte")
    void lesDeuxALaFois() {
        RecurrenceEvidence deux = RecurrenceEvidence.of(CLOTURE,
                List.of(LocalDate.of(2026, 3, 17), LocalDate.of(2026, 9, 2)));

        assertThat(deux.timings())
                .containsExactly(RecurrenceTiming.BEFORE_CLOSURE, RecurrenceTiming.AFTER_CLOSURE);
        // L'inverse laisserait disqualifier une recidive veritable en produisant
        // une recidive ancienne.
        assertThat(deux.imposedAnswer()).contains(false);
        assertThat(deux.allows(true)).isFalse();
    }

    @Test
    @DisplayName("le jour de la clôture compte comme « avant »")
    void leJourMeme() {
        RecurrenceEvidence leJourMeme = RecurrenceEvidence.of(CLOTURE,
                List.of(LocalDate.of(2026, 6, 30)));

        // Une piece sortie le jour meme n'a pas pu beneficier d'une disposition
        // prise ce jour-la.
        assertThat(leJourMeme.imposedAnswer()).contains(true);
    }

    @Test
    @DisplayName("un dossier non clos ne situe rien")
    void sansCloture() {
        RecurrenceEvidence rien = RecurrenceEvidence.of(null,
                List.of(LocalDate.of(2026, 9, 2)));

        assertThat(rien.imposedAnswer()).isEmpty();
        assertThat(rien.allows(true)).isTrue();
        assertThat(rien.allows(false)).isTrue();
    }

    @Test
    @DisplayName("une récidive sans date de fabrication ne se situe pas")
    void sansDateDeFabrication() {
        RecurrenceEvidence rien = RecurrenceEvidence.of(CLOTURE, Arrays.asList((LocalDate) null));

        // Deviner la placerait d'un cote ou de l'autre au hasard, donc
        // trancherait un verdict sur une invention.
        assertThat(rien.imposedAnswer()).isEmpty();
        assertThat(rien.timings()).isEmpty();
    }

    @Test
    @DisplayName("le refus se lit : il dit de quel côté la récidive est née")
    void leRefusSeLit() {
        assertThat(RecurrenceEvidence.of(CLOTURE, List.of(LocalDate.of(2026, 9, 2)))
                .refusal(true))
                .contains("APRES");
        assertThat(RecurrenceEvidence.of(CLOTURE, List.of(LocalDate.of(2026, 3, 17)))
                .refusal(false))
                .contains("AVANT");
    }

    @Test
    @DisplayName("aucune récidive déclarée : la valeur neutre vaut la liste vide")
    void valeurNeutre() {
        assertThat(RecurrenceEvidence.none().imposedAnswer()).isEmpty();
        assertThat(RecurrenceEvidence.none().timings()).isEmpty();
    }
}
