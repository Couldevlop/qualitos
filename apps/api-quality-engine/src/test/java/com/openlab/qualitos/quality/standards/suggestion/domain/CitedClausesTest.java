package com.openlab.qualitos.quality.standards.suggestion.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CitedClausesTest {

    static List<String> codes(String title, String text) {
        return CitedClauses.in(DocumentOpening.of(title, List.of(text))).codes();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Dossier_de_conformité___7.2_Compétences__ISO_9001", "7.2 Compétences", "Compétences (ISO 9001 § 7.2)",
            "Compétences 7.2.", "ISO 9001:2015-7.2"})
    void un_numero_dans_le_titre_suffit(String title) {
        assertThat(codes(title, "")).containsExactly("7.2");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Procédure v4.1", "Procédure version 4.1", "Procédure_rév._4.1", "Procédure V 4.1", "Plan du 30.12.2026",
            "Tige de 5.2mm", "Matrice QE-REG-72", "ISO 9001", ""})
    void une_version_une_date_une_mesure_ou_une_reference_n_est_pas_une_clause(String title) {
        assertThat(codes(title, "")).isEmpty();
    }

    @Test
    void dans_le_texte_le_numero_doit_etre_annonce() {
        assertThat(codes("Dossier", "1.1 Objet 5.1 Rôles. Voir la clause 7.2, les Exigences 8.5.2 et le §9.1.3."))
                .containsExactly("7.2", "8.5.2", "9.1.3");
        assertThat(codes("Dossier", "Sous-clause A.5.1 et sousclause 6.1")).containsExactly("A.5.1");
    }

    @Test
    void le_titre_passe_avant_le_texte_et_une_clause_repetee_compte_une_fois() {
        assertThat(codes("Compétences 7.2", "Clause 8.1 puis clause 7.2")).containsExactly("7.2", "8.1");
    }

    @Test
    void une_clause_citee_couvre_ses_exigences_et_elles_seules() {
        assertThat(CitedClauses.covers("7.2", "7.2")).isTrue();
        assertThat(CitedClauses.covers("7.2", "7.2.1")).isTrue();
        assertThat(CitedClauses.covers("7.2", "7.20")).isFalse();
        assertThat(CitedClauses.covers("7.2.1", "7.2")).isFalse();
    }
}
