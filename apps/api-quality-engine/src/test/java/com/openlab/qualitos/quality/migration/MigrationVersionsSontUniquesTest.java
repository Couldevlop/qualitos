package com.openlab.qualitos.quality.migration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * DEUX MIGRATIONS NE PARTAGENT PAS UNE VERSION.
 *
 * <p>Flyway refuse de démarrer quand c'est le cas. La conséquence n'est pas
 * locale : la base de test ne se monte plus du tout, et TOUTES les épreuves
 * PostgreSQL tombent d'un coup — une trentaine de rouges sur un défaut qui n'a
 * rien à voir avec ce qu'elles vérifient. On cherche le bogue dans le code
 * qu'on vient d'écrire ; il est dans un nom de fichier.
 *
 * <p>Le piège est bête et se tend tout seul : on cherche « la dernière
 * version » en listant le dossier, et un tri LEXICAL place « V99 » APRÈS
 * « V100 ». Tout ce qui dépasse la centaine disparaît de la vue, et la
 * prochaine version semble libre alors qu'elle est prise depuis longtemps.
 *
 * <p>Ce banc ne démarre rien et ne touche aucune base : il lit des noms de
 * fichiers. Il rend l'échec immédiat et lisible, là où il coûtait un cycle
 * d'intégration complet.
 *
 * <p>Les bancs voisins de ce paquet exécutent les migrations contre PostgreSQL
 * pour vérifier leur CONTENU — contraintes, colonnes, reprises de données.
 * Aucun ne regarde leurs noms, et c'est par là que la panne est arrivée.
 */
class MigrationVersionsSontUniquesTest {

    /** {@code V190__capa_cle_du_projet_dmaic.sql} -> version « 190 ». */
    private static final Pattern VERSIONNEE = Pattern.compile("^V(\\d+(?:[._]\\d+)*)__.+\\.sql$");

    /**
     * Les dossiers de migration du dépôt, et non du seul module.
     *
     * <p>Le défaut s'est produit dans le moteur, mais le piège est le même
     * partout : un banc qui ne couvrirait que son propre module laisserait les
     * autres l'apprendre en production.
     */
    private static final List<String> MODULES =
            List.of("api-quality-engine", "api-core", "api-iot-hub");

    @Test
    @DisplayName("aucune version de migration n'est portée par deux fichiers")
    void aucuneVersionEnDouble() throws IOException {
        List<String> collisions = new ArrayList<>();

        for (String module : MODULES) {
            Path dossier = racineDuDepot().resolve(
                    "apps/" + module + "/src/main/resources/db/migration");
            if (!Files.isDirectory(dossier)) {
                continue;
            }
            Map<String, List<String>> parVersion = new LinkedHashMap<>();
            try (Stream<Path> fichiers = Files.list(dossier)) {
                fichiers.map(p -> p.getFileName().toString()).sorted().forEach(nom -> {
                    Matcher m = VERSIONNEE.matcher(nom);
                    if (m.matches()) {
                        parVersion.computeIfAbsent(m.group(1), v -> new ArrayList<>()).add(nom);
                    }
                });
            }
            // Au moins une migration lue : un chemin devenu faux rendrait ce
            // banc vert pour la seule raison qu'il ne regarde plus rien.
            assertThat(parVersion)
                    .as("aucune migration lue dans %s -- le chemin est-il encore bon ?", dossier)
                    .isNotEmpty();

            parVersion.forEach((version, noms) -> {
                if (noms.size() > 1) {
                    collisions.add(module + " V" + version + " : " + String.join(", ", noms));
                }
            });
        }

        assertThat(collisions)
                .as("Flyway refuse de demarrer, et TOUTE la base de test tombe avec lui. "
                        + "Renumeroter sur la version la plus haute, trouvee par un tri "
                        + "NUMERIQUE : en lexical, V99 passe apres V100.")
                .isEmpty();
    }

    /** La racine du dépôt, remontée depuis le répertoire de travail du module. */
    private static Path racineDuDepot() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("apps"))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("racine du depot introuvable depuis "
                    + Path.of("").toAbsolutePath());
        }
        return p;
    }
}
