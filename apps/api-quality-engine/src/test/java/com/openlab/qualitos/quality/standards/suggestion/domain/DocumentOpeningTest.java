package com.openlab.qualitos.quality.standards.suggestion.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentOpeningTest {

    @Test
    void le_titre_sans_ses_parentheses_precede_le_debut_du_texte() {
        DocumentOpening opening = DocumentOpening.of("Procédure  de traçabilité (ISO 9001 § 8.5.2)",
                List.of("Objet :\n\n définir", "les règles"));

        assertThat(opening.title()).isEqualTo("Procédure de traçabilité (ISO 9001 § 8.5.2)");
        assertThat(opening.text()).isEqualTo("Procédure de traçabilité. Objet : définir les règles");
    }

    @Test
    void seuls_les_500_premiers_caracteres_du_texte_sont_retenus() {
        assertThat(DocumentOpening.of("T", List.of("a".repeat(600))).text()).isEqualTo("T. " + "a".repeat(500));
    }

    @Test
    void un_titre_absent_ou_tout_entre_parentheses_laisse_le_texte_seul() {
        assertThat(DocumentOpening.of(null, List.of("Objet")).text()).isEqualTo("Objet");
        assertThat(DocumentOpening.of("(brouillon)", List.of("Objet")).text()).isEqualTo("Objet");
    }

    @Test
    void un_titre_demesure_est_borne() {
        assertThat(DocumentOpening.of("t".repeat(400), List.of("x")).title()).hasSize(255);
    }

    @Test
    void le_nom_du_fichier_donne_le_titre_sans_chemin_ni_extension() {
        assertThat(DocumentOpening.titleOfFile("C:\\docs\\PR-ACH.v2.pdf")).isEqualTo("PR-ACH.v2");
        assertThat(DocumentOpening.titleOfFile("dossier/Audit interne")).isEqualTo("Audit interne");
        assertThat(DocumentOpening.titleOfFile(".pdf")).isEqualTo(".pdf");
        assertThat(DocumentOpening.titleOfFile(null)).isEmpty();
    }
}
