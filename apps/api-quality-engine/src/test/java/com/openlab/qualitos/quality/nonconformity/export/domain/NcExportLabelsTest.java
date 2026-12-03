package com.openlab.qualitos.quality.nonconformity.export.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class NcExportLabelsTest {

    @Test
    @DisplayName("un libelle manquant se remplace par le code : l'oubli se VOIT dans le fichier")
    void libelleManquant() {
        NcExportLabels libelles = new NcExportLabels(Map.of("REFERENCE", "Reference"), Map.of());

        assertThat(libelles.header(NcExportColumn.REFERENCE)).isEqualTo("Reference");
        assertThat(libelles.header(NcExportColumn.STATUS)).isEqualTo("STATUS");
        assertThat(libelles.value("OPEN")).isEqualTo("OPEN");
    }

    @Test
    @DisplayName("la casse et les espaces ne font pas echouer la traduction : la table vient d'une requete")
    void casseEtEspaces() {
        NcExportLabels libelles = new NcExportLabels(
                Map.of(" reference ", " Référence "), Map.of("open", "Ouverte"));

        assertThat(libelles.header(NcExportColumn.REFERENCE)).isEqualTo("Référence");
        assertThat(libelles.value(" Open ")).isEqualTo("Ouverte");
    }

    @Test
    @DisplayName("une table sale ne fait pas tomber le serveur : cle vide, valeur nulle, tout est ecarte")
    void tableSale() {
        Map<String, String> sale = new HashMap<>();
        sale.put("REFERENCE", null);
        sale.put("", "vide");
        sale.put("  ", "blanc");
        sale.put("STATUS", "  ");
        sale.put(null, "nulle");

        NcExportLabels libelles = new NcExportLabels(sale, null);

        assertThat(libelles.header(NcExportColumn.REFERENCE)).isEqualTo("REFERENCE");
        assertThat(libelles.header(NcExportColumn.STATUS)).isEqualTo("STATUS");
        assertThat(libelles.values()).isEmpty();
    }

    @Test
    @DisplayName("un code nul ou vide se rend tel quel, sans traduction ni exception")
    void codeVide() {
        NcExportLabels libelles = NcExportLabels.none();

        assertThat(libelles.value(null)).isNull();
        assertThat(libelles.value("")).isEmpty();
        assertThat(libelles.value("   ")).isEqualTo("   ");
    }
}
