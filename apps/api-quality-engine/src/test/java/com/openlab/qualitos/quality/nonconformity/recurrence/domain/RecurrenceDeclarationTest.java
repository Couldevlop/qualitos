package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * La declaration de recidive, en JUnit nu : aucun contexte Spring, aucune base.
 * C'est tout l'interet de la mettre dans le domaine (CLAUDE.md §18.3 #7).
 */
class RecurrenceDeclarationTest {

    private static final UUID PRECEDENT = UUID.randomUUID();
    private static final UUID AUTRE = UUID.randomUUID();
    private static final LocalDate FABRIQUE_LE = LocalDate.of(2026, 3, 12);

    @Test
    @DisplayName("sans aucun lien coche, la date de fabrication n'est pas exigee")
    void sansLien_laDateNEstPasExigee() {
        RecurrenceDeclaration d = RecurrenceDeclaration.of(List.of(), null, null);

        assertThat(d.previousNcIds()).isEmpty();
        assertThat(d.declaresRecurrence()).isFalse();
        assertThat(d.manufacturedOn()).isNull();
    }

    @Test
    @DisplayName("des qu'un lien est coche, la date de fabrication devient obligatoire")
    void avecUnLien_laDateEstObligatoire() {
        // Un refus ADRESSE AU DECLARANT, pas le signalement d'un appelant casse :
        // c'est le type de l'exception qui autorise l'affichage, et sa raison
        // nomme le geste qui le leve (ADR 0148).
        assertThatThrownBy(() -> RecurrenceDeclaration.of(List.of(PRECEDENT), null, null))
                .isInstanceOf(RecurrenceDeclarationException.class)
                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories
                        .throwable(RecurrenceDeclarationException.class))
                .extracting(RecurrenceDeclarationException::reasons)
                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.list(String.class))
                .singleElement(org.assertj.core.api.InstanceOfAssertFactories.STRING)
                .contains("Indiquez quand le produit");
    }

    @Test
    @DisplayName("un lien coche avec sa date est accepte, et se declare comme recidive")
    void avecUnLienEtSaDate_laDeclarationTient() {
        RecurrenceDeclaration d = RecurrenceDeclaration.of(List.of(PRECEDENT), FABRIQUE_LE, null);

        assertThat(d.declaresRecurrence()).isTrue();
        assertThat(d.previousNcIds()).containsExactly(PRECEDENT);
        assertThat(d.manufacturedOn()).isEqualTo(FABRIQUE_LE);
    }

    @Test
    @DisplayName("la meme case cochee deux fois ne fait pas deux recidives")
    void lesDoublonsSontReduits() {
        RecurrenceDeclaration d = RecurrenceDeclaration.of(
                List.of(PRECEDENT, AUTRE, PRECEDENT), FABRIQUE_LE, null);

        assertThat(d.previousNcIds()).containsExactly(PRECEDENT, AUTRE);
    }

    @Test
    @DisplayName("la liste des liens est rendue intacte meme si l'appelant modifie la sienne")
    void laListeEstCopiee() {
        List<UUID> mutable = new java.util.ArrayList<>(List.of(PRECEDENT));
        RecurrenceDeclaration d = RecurrenceDeclaration.of(mutable, FABRIQUE_LE, null);
        mutable.clear();

        assertThat(d.previousNcIds()).containsExactly(PRECEDENT);
    }

    @Test
    @DisplayName("une date de fabrication sans lien reste permise : c'est une donnee de l'ecart")
    void laDateSeulePasse() {
        RecurrenceDeclaration d = RecurrenceDeclaration.of(List.of(), FABRIQUE_LE, null);

        assertThat(d.declaresRecurrence()).isFalse();
        assertThat(d.manufacturedOn()).isEqualTo(FABRIQUE_LE);
    }

    @Test
    @DisplayName("un lien nul dans la liste est refuse, il signale un appelant casse")
    void unLienNulEstRefuse() {
        List<UUID> avecNul = new java.util.ArrayList<>();
        avecNul.add(null);

        assertThatThrownBy(() -> RecurrenceDeclaration.of(avecNul, FABRIQUE_LE, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("la reference de production, lot ou OF, se transporte telle quelle")
    void laReferenceDeProductionSeTransporte() {
        ProductionReference lot = ProductionReference.batch("L2026-1187");

        RecurrenceDeclaration d = RecurrenceDeclaration.of(List.of(PRECEDENT), FABRIQUE_LE, lot);

        assertThat(d.productionReference()).isEqualTo(lot);
    }

    @Test
    @DisplayName("au-dela de la borne, la declaration est refusee : l'ecran n'en propose jamais tant")
    void auDelaDeLaBorne_refus() {
        List<UUID> trop = new java.util.ArrayList<>();
        for (int i = 0; i <= RecurrenceDeclaration.MAX_LINKS; i++) {
            trop.add(UUID.randomUUID());
        }

        assertThatThrownBy(() -> RecurrenceDeclaration.of(trop, FABRIQUE_LE, null))
                .isInstanceOf(RecurrenceDeclarationException.class);
    }

    @Test
    @DisplayName("la borne exacte passe : elle borne, elle n'ampute pas")
    void laBorneExactePasse() {
        List<UUID> pile = new java.util.ArrayList<>();
        for (int i = 0; i < RecurrenceDeclaration.MAX_LINKS; i++) {
            pile.add(UUID.randomUUID());
        }

        assertThat(RecurrenceDeclaration.of(pile, FABRIQUE_LE, null).previousNcIds())
                .hasSize(RecurrenceDeclaration.MAX_LINKS);
    }
}
