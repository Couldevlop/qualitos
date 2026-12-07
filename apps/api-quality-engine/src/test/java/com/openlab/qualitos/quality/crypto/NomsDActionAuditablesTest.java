package com.openlab.qualitos.quality.crypto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * LE JOURNAL REFUSE CE QUI NE RESPECTE PAS SA FORME.
 *
 * <p>{@code audit_events} contraint le nom d'action (V26) :
 * {@code CHECK (action ~ '^[a-z][a-z0-9._-]{1,99}$')}. Un nom hors forme n'est
 * pas corrigé à l'insertion — la ligne est REJETÉE. Et comme l'écriture du
 * journal ne défait pas le geste qu'elle devait tracer, le geste réussit
 * SANS LAISSER DE TRACE : c'est exactement ce qui est arrivé à l'émission du
 * rapport 8D, écrite {@code EIGHTD_REPORT_ISSUED} quand tout le reste du
 * moteur écrit {@code capa.case.opened} ou {@code moc.settings.updated}.
 *
 * <p>Ce banc relit donc les constantes du code source plutôt que de redire une
 * liste : une constante ajoutée demain est couverte sans qu'on y pense.
 */
class NomsDActionAuditablesTest {

    /** La contrainte de V26__create_audit_event_log.sql, mot pour mot. */
    private static final Pattern FORME = Pattern.compile("^[a-z][a-z0-9._-]{1,99}$");

    private static final Pattern DECLARATION =
            Pattern.compile("String\s+ACTION\s*=\s*\"([^\"]*)\"");

    private static final Path SOURCES = Path.of("src/main/java");

    @Test
    @DisplayName("toute constante ACTION du moteur respecte la forme imposee par la base")
    void toutesLesActionsRespectentLaForme() throws IOException {
        List<String> horsForme = new ArrayList<>();
        List<String> vues = new ArrayList<>();

        try (Stream<Path> fichiers = Files.walk(SOURCES)) {
            for (Path fichier : fichiers.filter(f -> f.toString().endsWith(".java")).toList()) {
                Matcher m = DECLARATION.matcher(Files.readString(fichier));
                while (m.find()) {
                    String action = m.group(1);
                    vues.add(action);
                    if (!FORME.matcher(action).matches()) {
                        horsForme.add(action + "  (" + fichier + ")");
                    }
                }
            }
        }

        // Sans cette garde, un jour où le motif ne trouverait plus rien, le banc
        // passerait au vert en n'ayant RIEN verifie.
        assertThat(vues).as("aucune constante ACTION trouvee : le banc ne verifie plus rien")
                .isNotEmpty();
        assertThat(horsForme)
                .withFailMessage("Ces noms d'action seront REJETES par audit_events, et le geste"
                        + " qu'ils devaient tracer reussira sans trace : %s", horsForme)
                .isEmpty();
    }

    @Test
    @DisplayName("la forme attendue est bien celle de la base, et non une regle inventee ici")
    void laFormeEstCelleDeLaBase() {
        assertThat(FORME.matcher("capa.case.opened").matches()).isTrue();
        assertThat(FORME.matcher("authz.member.roles-replaced").matches()).isTrue();
        assertThat(FORME.matcher("eightd.report.issued").matches()).isTrue();
        assertThat(FORME.matcher("EIGHTD_REPORT_ISSUED").matches()).isFalse();
        assertThat(FORME.matcher("Capa.opened").matches()).isFalse();
        assertThat(FORME.matcher("1capa").matches()).isFalse();
    }
}
