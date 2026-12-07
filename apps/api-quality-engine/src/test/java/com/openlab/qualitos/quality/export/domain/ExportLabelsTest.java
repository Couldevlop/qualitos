package com.openlab.qualitos.quality.export.domain;

import com.openlab.qualitos.quality.nonconformity.export.domain.NcExportColumn;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ExportLabelsTest {

    @Test
    @DisplayName("un libelle manquant se remplace par le code : l'oubli se VOIT dans le fichier")
    void libelleManquant() {
        ExportLabels libelles = new ExportLabels(Map.of("REFERENCE", "Reference"), Map.of());

        assertThat(libelles.header("REFERENCE")).isEqualTo("Reference");
        assertThat(libelles.header("STATUS")).isEqualTo("STATUS");
        assertThat(libelles.value("OPEN")).isEqualTo("OPEN");
    }

    @Test
    @DisplayName("la casse et les espaces ne font pas echouer la traduction : la table vient d'une requete")
    void casseEtEspaces() {
        ExportLabels libelles = new ExportLabels(
                Map.of(" reference ", " Référence "), Map.of("open", "Ouverte"));

        assertThat(libelles.header("REFERENCE")).isEqualTo("Référence");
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

        ExportLabels libelles = new ExportLabels(sale, null);

        assertThat(libelles.header("REFERENCE")).isEqualTo("REFERENCE");
        assertThat(libelles.header("STATUS")).isEqualTo("STATUS");
        assertThat(libelles.values()).isEmpty();
    }

    @Test
    @DisplayName("un code nul ou vide se rend tel quel, sans traduction ni exception")
    void codeVide() {
        ExportLabels libelles = ExportLabels.none();

        assertThat(libelles.value(null)).isNull();
        assertThat(libelles.value("")).isEmpty();
        assertThat(libelles.value("   ")).isEqualTo("   ");
    }
}
