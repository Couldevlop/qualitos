package com.openlab.qualitos.quality.supplier.export.domain;

import com.openlab.qualitos.quality.export.domain.ExportLabels;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Les colonnes d'un registre d'écarts fournisseurs.
 *
 * <p>JUnit nu, aucun contexte Spring : c'est l'intérêt d'un domaine sans
 * cadre. Ce qui compte ici : les codes passent par les mots du demandeur, les
 * booléens aussi — écrire « Oui » dans le serveur figerait le français —, et
 * une donnée absente rend {@code null} plutôt qu'un tiret inventé.
 */
class SupplierNcExportColumnTest {

    static final ExportLabels MOTS = new ExportLabels(
            Map.of("REFERENCE", "Référence", "STATUS", "Statut"),
            Map.of("OPEN", "Ouverte", "MAJOR", "Majeure", "YES", "Oui", "NO", "Non"));

    private static SupplierNcExportRow complet() {
        return new SupplierNcExportRow("Sup-NC-2026-0007", "FRN-004", "Aciers du Nord",
                "L-4471", "CAP-12", 240, "Jeu au montage.", "MAJOR", "OPEN",
                LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 20), "Outil remplace.",
                true, false, 3L, Instant.parse("2026-11-02T08:00:00Z"));
    }

    private static SupplierNcExportRow vide() {
        return new SupplierNcExportRow(null, null, null, null, null, null, null, null, null,
                null, null, null, false, false, 0L, null);
    }

    @Test
    @DisplayName("SEIZE COLONNES, dans l'ordre du modele : c'est lui qui fixe l'ordre du fichier")
    void seizeColonnesOrdonnees() {
        assertThat(SupplierNcExportColumn.values()).hasSize(16);
        assertThat(SupplierNcExportColumn.values()[0]).isEqualTo(SupplierNcExportColumn.REFERENCE);
        assertThat(SupplierNcExportColumn.values()[1]).isEqualTo(SupplierNcExportColumn.SUPPLIER_CODE);
    }

    @Test
    @DisplayName("le texte sort tel quel, sans passer par les libelles")
    void texteTelQuel() {
        SupplierNcExportRow r = complet();
        assertThat(SupplierNcExportColumn.REFERENCE.cell(r, MOTS)).isEqualTo("Sup-NC-2026-0007");
        assertThat(SupplierNcExportColumn.SUPPLIER_NAME.cell(r, MOTS)).isEqualTo("Aciers du Nord");
        assertThat(SupplierNcExportColumn.LOT.cell(r, MOTS)).isEqualTo("L-4471");
        assertThat(SupplierNcExportColumn.PART_NUMBER.cell(r, MOTS)).isEqualTo("CAP-12");
        assertThat(SupplierNcExportColumn.PART_QUANTITY.cell(r, MOTS)).isEqualTo("240");
        assertThat(SupplierNcExportColumn.DESCRIPTION.cell(r, MOTS)).isEqualTo("Jeu au montage.");
        assertThat(SupplierNcExportColumn.RESOLUTION.cell(r, MOTS)).isEqualTo("Outil remplace.");
        assertThat(SupplierNcExportColumn.DOCUMENT_COUNT.cell(r, MOTS)).isEqualTo("3");
    }

    @Test
    @DisplayName("LES CODES PASSENT PAR LES MOTS DU DEMANDEUR : le serveur n'en porte aucun")
    void codesTraduits() {
        SupplierNcExportRow r = complet();
        assertThat(SupplierNcExportColumn.STATUS.cell(r, MOTS)).isEqualTo("Ouverte");
        assertThat(SupplierNcExportColumn.SEVERITY.cell(r, MOTS)).isEqualTo("Majeure");
    }

    @Test
    @DisplayName("LES BOOLEENS AUSSI : YES/NO rejoignent la table, ils ne s'ecrivent pas « Oui »")
    void booleensTraduits() {
        SupplierNcExportRow r = complet();
        assertThat(SupplierNcExportColumn.EIGHT_D_REQUESTED.cell(r, MOTS)).isEqualTo("Oui");
        assertThat(SupplierNcExportColumn.EIGHT_D_RECEIVED.cell(r, MOTS)).isEqualTo("Non");
    }

    @Test
    @DisplayName("sans libelle fourni, le CODE BRUT sort : l'oubli se voit dans le fichier")
    void sansLibelleLeCodeSort() {
        SupplierNcExportRow r = complet();
        assertThat(SupplierNcExportColumn.STATUS.cell(r, ExportLabels.none())).isEqualTo("OPEN");
        assertThat(SupplierNcExportColumn.EIGHT_D_REQUESTED.cell(r, ExportLabels.none()))
                .isEqualTo("YES");
    }

    @Test
    @DisplayName("LES DATES DE CALENDRIER RESTENT LE JOUR CONSTATE : aucun fuseau ne les decale")
    void datesSansFuseau() {
        SupplierNcExportRow r = complet();
        assertThat(SupplierNcExportColumn.DETECTED_ON.cell(r, MOTS)).isEqualTo("2026-11-02");
        assertThat(SupplierNcExportColumn.RESOLVED_ON.cell(r, MOTS)).isEqualTo("2026-11-20");
    }

    @Test
    @DisplayName("une donnee absente rend null, et non un tiret invente")
    void absenceRendNull() {
        SupplierNcExportRow r = vide();
        assertThat(SupplierNcExportColumn.REFERENCE.cell(r, MOTS)).isNull();
        assertThat(SupplierNcExportColumn.LOT.cell(r, MOTS)).isNull();
        assertThat(SupplierNcExportColumn.PART_QUANTITY.cell(r, MOTS)).isNull();
        assertThat(SupplierNcExportColumn.DETECTED_ON.cell(r, MOTS)).isNull();
        assertThat(SupplierNcExportColumn.RESOLVED_ON.cell(r, MOTS)).isNull();
        assertThat(SupplierNcExportColumn.CREATED_AT.cell(r, MOTS)).isNull();
        assertThat(SupplierNcExportColumn.SEVERITY.cell(r, MOTS)).isNull();
    }

    @Test
    @DisplayName("l'instant de creation sort en ISO, lui, car c'est un instant et non un jour")
    void instantEnIso() {
        assertThat(SupplierNcExportColumn.CREATED_AT.cell(complet(), MOTS))
                .isEqualTo("2026-11-02T08:00:00Z");
    }

    @Test
    @DisplayName("un faux booleen sans libelle sort NO, jamais une cellule vide")
    void fauxSansLibelle() {
        assertThat(SupplierNcExportColumn.EIGHT_D_RECEIVED.cell(vide(), ExportLabels.none()))
                .isEqualTo("NO");
    }
}
