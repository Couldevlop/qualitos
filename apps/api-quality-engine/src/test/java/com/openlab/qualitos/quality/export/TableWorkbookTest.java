package com.openlab.qualitos.quality.export;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** JUnit nu : ce classeur ne connaît ni base ni contexte. */
class TableWorkbookTest {

    private static Sheet relire(byte[] octets) throws Exception {
        try (Workbook classeur = new XSSFWorkbook(new ByteArrayInputStream(octets))) {
            return classeur.getSheetAt(0);
        }
    }

    @Test
    @DisplayName("les en-tetes et les lignes se relisent a leur place")
    void enTetesEtLignes() throws Exception {
        byte[] octets = TableWorkbook.build("Ecarts", List.of("Référence", "Titre"),
                List.of(List.of("NC-1", "Fuite"), List.of("NC-2", "Rayure")));

        try (Workbook classeur = new XSSFWorkbook(new ByteArrayInputStream(octets))) {
            Sheet onglet = classeur.getSheetAt(0);
            assertThat(onglet.getSheetName()).isEqualTo("Ecarts");
            assertThat(onglet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Référence");
            assertThat(onglet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("NC-1");
            assertThat(onglet.getRow(2).getCell(1).getStringCellValue()).isEqualTo("Rayure");
        }
    }

    @Test
    @DisplayName("UN INTITULE QUI COMMENCE PAR '=' RESTE DU TEXTE : pas de formule executee a l'ouverture")
    void pasDInjectionDeFormule() throws Exception {
        // Le cas reel : quelqu'un saisit cet intitule dans la fiche de l'ecart,
        // et le classeur part par courriel. Rendu en formule, il s'executerait
        // sur le poste du destinataire.
        String mechant = "=1+1";
        byte[] octets = TableWorkbook.build("F", List.of("Titre"), List.of(List.of(mechant)));

        try (Workbook classeur = new XSSFWorkbook(new ByteArrayInputStream(octets))) {
            Cell cellule = classeur.getSheetAt(0).getRow(1).getCell(0);
            assertThat(cellule.getCellType()).isEqualTo(CellType.STRING);
            assertThat(cellule.getStringCellValue()).isEqualTo(mechant);
        }
    }

    @Test
    @DisplayName("une cellule nulle ou vide ne cree pas de cellule : elle se filtre comme un vide")
    void celluleAbsente() throws Exception {
        byte[] octets = TableWorkbook.build("F", List.of("A", "B"),
                List.of(Arrays.asList(null, ""), List.of("x", "y")));

        try (Workbook classeur = new XSSFWorkbook(new ByteArrayInputStream(octets))) {
            assertThat(classeur.getSheetAt(0).getRow(1).getCell(0)).isNull();
            assertThat(classeur.getSheetAt(0).getRow(1).getCell(1)).isNull();
        }
    }

    @Test
    @DisplayName("sans aucune ligne, le classeur s'ecrit quand meme : il porte ses en-tetes")
    void sansLigne() throws Exception {
        byte[] octets = TableWorkbook.build("F", List.of("A"), List.of());

        try (Workbook classeur = new XSSFWorkbook(new ByteArrayInputStream(octets))) {
            assertThat(classeur.getSheetAt(0).getRow(0).getCell(0).getStringCellValue()).isEqualTo("A");
            assertThat(classeur.getSheetAt(0).getLastRowNum()).isZero();
        }
    }

    @Test
    @DisplayName("UNE LIGNE DECALEE EST REFUSEE : elle se lirait comme une donnee juste")
    void ligneDecalee() {
        assertThatThrownBy(() -> TableWorkbook.build("F", List.of("A", "B"), List.of(List.of("seul"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("1 cellules pour 2 colonnes");
    }

    @Test
    @DisplayName("sans en-tete, on refuse : un classeur sans colonne ne dit rien")
    void sansEnTete() {
        assertThatThrownBy(() -> TableWorkbook.build("F", List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TableWorkbook.build("F", null, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("une colonne tres large est bornee : au-dela elle cesse d'etre lisible")
    void largeurBornee() throws Exception {
        String tres = "x".repeat(500);
        byte[] octets = TableWorkbook.build("F", List.of("A"), List.of(List.of(tres)));

        try (Workbook classeur = new XSSFWorkbook(new ByteArrayInputStream(octets))) {
            assertThat(classeur.getSheetAt(0).getColumnWidth(0)).isLessThanOrEqualTo(60 * 256);
        }
    }

    @Test
    @DisplayName("l'auto-filtre couvre toutes les lignes : on extrait pour trier et filtrer")
    void autoFiltre() throws Exception {
        List<List<String>> lignes = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            lignes.add(List.of("l" + i));
        }
        byte[] octets = TableWorkbook.build("F", List.of("A"), lignes);

        try (XSSFWorkbook classeur = new XSSFWorkbook(new ByteArrayInputStream(octets))) {
            XSSFSheet onglet = classeur.getSheetAt(0);
            // L'en-tete reste visible quand on descend dans les lignes.
            assertThat(onglet.getPaneInformation().getHorizontalSplitTopRow()).isEqualTo((short) 1);
            // Et l'auto-filtre couvre l'en-tete plus les cinq lignes.
            assertThat(onglet.getCTWorksheet().getAutoFilter().getRef()).isEqualTo("A1:A6");
        }
    }
}
