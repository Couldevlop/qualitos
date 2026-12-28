package com.openlab.qualitos.quality.standards.suggestion.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PassageLocatorTest {

    static final List<String> PAGES = List.of(
            "Politique qualité\nNous nous engageons à améliorer en continu l’efficacité de notre système de management.",
            "La direction s'assure que la politique est communiquée à tous les niveaux.");

    @Test
    void retrouve_la_page_reelle_de_la_citation() {
        assertThat(PassageLocator.pageOf(PAGES,
                "« Nous nous engageons à améliorer en continu l'efficacité de notre système de management… »"))
                .isZero();
        assertThat(PassageLocator.pageOf(PAGES, "la politique est   COMMUNIQUÉE à tous les niveaux")).isEqualTo(1);
    }

    @Test
    void une_citation_abregee_retrouve_ses_fragments_dans_l_ordre() {
        assertThat(PassageLocator.pageOf(PAGES, "Nous nous engageons ... notre système de management")).isZero();
        assertThat(PassageLocator.pageOf(PAGES, "notre système de management … Nous nous engageons")).isEqualTo(-1);
    }

    @Test
    void une_citation_inventee_ou_trop_courte_n_appuie_rien() {
        assertThat(PassageLocator.pageOf(PAGES, "Nous protégeons l'environnement en toutes circonstances"))
                .isEqualTo(-1);
        assertThat(PassageLocator.pageOf(PAGES, "Nous")).isEqualTo(-1);
        assertThat(PassageLocator.pageOf(PAGES, null)).isEqualTo(-1);
        assertThat(PassageLocator.pageOf(PAGES, "… …")).isEqualTo(-1);
    }

    @Test
    void une_reference_ajoutee_apres_la_citation_est_retiree() {
        for (String reference : List.of("(§1)", "(1. Objet et champ d'application)", "(p. 2)", "(Section 4.2).")) {
            assertThat(PassageLocator.locate(PAGES, "« la politique est communiquée à tous les niveaux » " + reference))
                    .as(reference)
                    .contains(new PassageLocator.Located(1, "« la politique est communiquée à tous les niveaux »"));
        }
    }

    @Test
    void une_parenthese_du_document_reste_dans_la_citation() {
        List<String> pages = List.of("Les dossiers sont conservés dix ans (article 7) par le service qualité.");
        assertThat(PassageLocator.locate(pages, "conservés dix ans (article 7)"))
                .contains(new PassageLocator.Located(0, "conservés dix ans (article 7)"));
    }

    @Test
    void retirer_la_reference_ne_sauve_pas_une_citation_inventee() {
        assertThat(PassageLocator.locate(PAGES, "Nous protégeons l'environnement en toutes circonstances (§1)")).isEmpty();
        assertThat(PassageLocator.locate(PAGES, "la politique est communiquée à tous les niveaux (et aux clients)"))
                .isEmpty();
        assertThat(PassageLocator.locate(PAGES, "Nous (§1)")).isEmpty();
        assertThat(PassageLocator.locate(PAGES, null)).isEmpty();
    }

    @Test
    void la_normalisation_ignore_casse_blancs_et_guillemets() {
        assertThat(PassageLocator.normalize(null)).isEmpty();
        assertThat(PassageLocator.normalize(" « L’Équipe »  \n \"dit\" “oui” [x] ‘a’ "))
                .isEqualTo("l'équipe dit oui x 'a'");
        assertThat(PassageLocator.fragments(null)).isEmpty();
    }
}
