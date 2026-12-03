package com.openlab.qualitos.quality.export.domain;

import com.openlab.qualitos.quality.nonconformity.export.domain.NcExportColumn;
import com.openlab.qualitos.quality.nonconformity.export.domain.NcExportRow;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** JUnit nu : aucune de ces règles n'a besoin de Spring (§18.3 #7). */
class ExportSelectionTest {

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
        assertThatThrownBy(() -> ExportSelection.of(NcExportColumn.class, List.of()))
                .isInstanceOf(ExportRefusedException.class)
                .hasMessage("Aucune colonne choisie.");
        assertThatThrownBy(() -> ExportSelection.of(NcExportColumn.class, null))
                .isInstanceOf(ExportRefusedException.class);
    }

    @Test
    @DisplayName("UNE COLONNE INCONNUE REFUSE TOUT : un fichier ampute passerait pour complet")
    void colonneInconnue() {
        assertThatThrownBy(() -> ExportSelection.of(NcExportColumn.class, List.of("REFERENCE", "SALAIRE")))
                .isInstanceOf(ExportRefusedException.class)
                .hasMessageContaining("SALAIRE");
    }

    @Test
    @DisplayName("le refus dit les colonnes acceptees : il doit se corriger sans lire le code")
    void refusInstructif() {
        try {
            ExportSelection.of(NcExportColumn.class, List.of("SALAIRE"));
        } catch (ExportRefusedException e) {
            assertThat(e.reasons()).singleElement().asString()
                    .contains("REFERENCE").contains("CUSTOMER");
        }
    }

    @Test
    @DisplayName("L'ORDRE DU FICHIER EST CELUI DU MODELE, pas celui des cases cochees")
    void ordreStable() {
        List<NcExportColumn> coche = ExportSelection
                .of(NcExportColumn.class, List.of("STATUS", "REFERENCE", "CUSTOMER")).columns();

        assertThat(coche).containsExactly(
                NcExportColumn.REFERENCE, NcExportColumn.CUSTOMER, NcExportColumn.STATUS);
    }

    @Test
    @DisplayName("deux fois la meme case ne fait pas deux colonnes")
    void dedoublonne() {
        assertThat(ExportSelection.of(NcExportColumn.class, List.of("REFERENCE", "reference", " REFERENCE "))
                .columns()).containsExactly(NcExportColumn.REFERENCE);
    }

    @Test
    @DisplayName("AUCUN LIBELLE DANS LE SERVEUR : sans traduction fournie, c'est le code qui sort")
    void sansLibelleFourni() {
        ExportSelection<NcExportRow, NcExportColumn> selection = ExportSelection.of(NcExportColumn.class, List.of("STATUS", "REFERENCE"));

        assertThat(selection.headers(ExportLabels.none()))
                .containsExactly("REFERENCE", "STATUS");
        assertThat(selection.cells(ECART, ExportLabels.none()))
                .containsExactly("Ext-NC-2026-0007", "OPEN");
    }

    @Test
    @DisplayName("les mots du demandeur sont ceux du fichier, en-tetes comme valeurs codees")
    void libellesDuDemandeur() {
        ExportLabels anglais = new ExportLabels(
                Map.of("REFERENCE", "Reference", "STATUS", "Status"),
                Map.of("OPEN", "Open"));
        ExportSelection<NcExportRow, NcExportColumn> selection = ExportSelection.of(NcExportColumn.class, List.of("REFERENCE", "STATUS"));

        assertThat(selection.headers(anglais)).containsExactly("Reference", "Status");
        assertThat(selection.cells(ECART, anglais)).containsExactly("Ext-NC-2026-0007", "Open");
    }

    @Test
    @DisplayName("la nature de l'ecart ne passe PAS par la table de traduction : elle vient du catalogue du client")
    void natureDejaResolue() {
        ExportLabels libelles = new ExportLabels(Map.of(),
                Map.of("ASPECT / FINITION", "jamais lu"));

        assertThat(ExportSelection.of(NcExportColumn.class, List.of("SUBCATEGORY")).cells(ECART, libelles))
                .containsExactly("Aspect / finition");
    }

    @Test
    @DisplayName("une date se rend en ISO : ni langue, ni confusion jour/mois, et elle se trie")
    void dateIso() {
        assertThat(ExportSelection.of(NcExportColumn.class, List.of("CREATED_AT")).cells(ECART, ExportLabels.none()))
                .containsExactly("2026-11-29");
    }

    @Test
    @DisplayName("UNE DATE DE SOIREE NE RECULE PAS D'UN JOUR : le fuseau est celui du metier")
    void dateDeSoiree() {
        // 22h40 UTC le 28 = 23h40 a Paris le 28. En UTC brut, une detection a
        // 23h30 Paris se lirait « le 28 » un jour, « le 29 » un autre.
        assertThat(ExportSelection.of(NcExportColumn.class, List.of("DETECTED_AT")).cells(ECART, ExportLabels.none()))
                .containsExactly("2026-11-28");
        assertThat(ZoneId.of("Europe/Paris")).isNotNull();
    }

    @Test
    @DisplayName("une date absente laisse la cellule vide, elle n'invente rien")
    void dateAbsente() {
        assertThat(ExportSelection.of(NcExportColumn.class, List.of("CLOSED_AT")).cells(ECART, ExportLabels.none()))
                .containsOnlyNulls();
    }

    @Test
    @DisplayName("toutes les colonnes : la fenetre les propose toutes cochees")
    void toutes() {
        assertThat(ExportSelection.all(NcExportColumn.class).columns())
                .containsExactly(NcExportColumn.values());
    }
}
