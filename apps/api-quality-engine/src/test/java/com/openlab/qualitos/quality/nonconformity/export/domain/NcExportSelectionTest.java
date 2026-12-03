package com.openlab.qualitos.quality.nonconformity.export.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** JUnit nu : aucune de ces règles n'a besoin de Spring (§18.3 #7). */
class NcExportSelectionTest {

    private static final NcExportRow ECART = new NcExportRow(
            "Ext-NC-2026-0007", "Rayure sur capot", "Renault",
            "PRODUCT", "Aspect / finition", "MAJOR", "OPEN", "EXTERNAL",
            "REF-4471 — Capot avant", "L-2211", "Marie Durand",
            Instant.parse("2026-11-28T22:40:00Z"), Instant.parse("2026-11-29T08:00:00Z"),
            "Trace de 4 cm", "Outil mal regle",
            null, null);

    @Test
    @DisplayName("SANS COLONNE, on refuse, et la raison nomme le geste")
    void sansColonne() {
        assertThatThrownBy(() -> NcExportSelection.of(List.of()))
                .isInstanceOf(NcExportException.class)
                .hasMessage("Aucune colonne choisie.");
        assertThatThrownBy(() -> NcExportSelection.of(null))
                .isInstanceOf(NcExportException.class);
    }

    @Test
    @DisplayName("UNE COLONNE INCONNUE REFUSE TOUT : un fichier ampute passerait pour complet")
    void colonneInconnue() {
        assertThatThrownBy(() -> NcExportSelection.of(List.of("REFERENCE", "SALAIRE")))
                .isInstanceOf(NcExportException.class)
                .hasMessageContaining("SALAIRE");
    }

    @Test
    @DisplayName("le refus dit les colonnes acceptees : il doit se corriger sans lire le code")
    void refusInstructif() {
        try {
            NcExportSelection.of(List.of("SALAIRE"));
        } catch (NcExportException e) {
            assertThat(e.reasons()).singleElement().asString()
                    .contains("REFERENCE").contains("CUSTOMER");
        }
    }

    @Test
    @DisplayName("L'ORDRE DU FICHIER EST CELUI DU MODELE, pas celui des cases cochees")
    void ordreStable() {
        List<NcExportColumn> coche = NcExportSelection
                .of(List.of("STATUS", "REFERENCE", "CUSTOMER")).columns();

        assertThat(coche).containsExactly(
                NcExportColumn.REFERENCE, NcExportColumn.CUSTOMER, NcExportColumn.STATUS);
    }

    @Test
    @DisplayName("deux fois la meme case ne fait pas deux colonnes")
    void dedoublonne() {
        assertThat(NcExportSelection.of(List.of("REFERENCE", "reference", " REFERENCE "))
                .columns()).containsExactly(NcExportColumn.REFERENCE);
    }

    @Test
    @DisplayName("AUCUN LIBELLE DANS LE SERVEUR : sans traduction fournie, c'est le code qui sort")
    void sansLibelleFourni() {
        NcExportSelection selection = NcExportSelection.of(List.of("STATUS", "REFERENCE"));

        assertThat(selection.headers(NcExportLabels.none()))
                .containsExactly("REFERENCE", "STATUS");
        assertThat(selection.cells(ECART, NcExportLabels.none()))
                .containsExactly("Ext-NC-2026-0007", "OPEN");
    }

    @Test
    @DisplayName("les mots du demandeur sont ceux du fichier, en-tetes comme valeurs codees")
    void libellesDuDemandeur() {
        NcExportLabels anglais = new NcExportLabels(
                Map.of("REFERENCE", "Reference", "STATUS", "Status"),
                Map.of("OPEN", "Open"));
        NcExportSelection selection = NcExportSelection.of(List.of("REFERENCE", "STATUS"));

        assertThat(selection.headers(anglais)).containsExactly("Reference", "Status");
        assertThat(selection.cells(ECART, anglais)).containsExactly("Ext-NC-2026-0007", "Open");
    }

    @Test
    @DisplayName("la nature de l'ecart ne passe PAS par la table de traduction : elle vient du catalogue du client")
    void natureDejaResolue() {
        NcExportLabels libelles = new NcExportLabels(Map.of(),
                Map.of("ASPECT / FINITION", "jamais lu"));

        assertThat(NcExportSelection.of(List.of("SUBCATEGORY")).cells(ECART, libelles))
                .containsExactly("Aspect / finition");
    }

    @Test
    @DisplayName("une date se rend en ISO : ni langue, ni confusion jour/mois, et elle se trie")
    void dateIso() {
        assertThat(NcExportSelection.of(List.of("CREATED_AT")).cells(ECART, NcExportLabels.none()))
                .containsExactly("2026-11-29");
    }

    @Test
    @DisplayName("UNE DATE DE SOIREE NE RECULE PAS D'UN JOUR : le fuseau est celui du metier")
    void dateDeSoiree() {
        // 22h40 UTC le 28 = 23h40 a Paris le 28. En UTC brut, une detection a
        // 23h30 Paris se lirait « le 28 » un jour, « le 29 » un autre.
        assertThat(NcExportSelection.of(List.of("DETECTED_AT")).cells(ECART, NcExportLabels.none()))
                .containsExactly("2026-11-28");
        assertThat(ZoneId.of("Europe/Paris")).isNotNull();
    }

    @Test
    @DisplayName("une date absente laisse la cellule vide, elle n'invente rien")
    void dateAbsente() {
        assertThat(NcExportSelection.of(List.of("CLOSED_AT")).cells(ECART, NcExportLabels.none()))
                .containsOnlyNulls();
    }

    @Test
    @DisplayName("toutes les colonnes : la fenetre les propose toutes cochees")
    void toutes() {
        assertThat(NcExportSelection.all().columns())
                .containsExactly(NcExportColumn.values());
    }
}
