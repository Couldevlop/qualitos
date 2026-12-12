package com.openlab.qualitos.quality.dmaic.resolution.application;

import java.time.LocalDate;
import java.util.List;

/**
 * Le rapport d'action corrective client (feuille « Client Claim Rapport » du
 * classeur), déjà résolu en texte : le moteur de mise en page n'a plus aucune
 * règle métier à connaître.
 *
 * <p>Le rapport est une suite d'ÉTAPES — D, M, A, I, C —, chacune faite de
 * blocs. C'est l'application qui décide ce que chaque étape porte et dans quel
 * ordre ; le moteur de mise en page ne sait que dessiner un bloc. Le modèle
 * d'avant nommait chaque rubrique dans sa signature : ajouter une question au
 * rapport demandait alors de toucher le modèle, le service ET le moteur.
 *
 * <p>Ce que la fiche porte d'obligatoire se retrouve ici : les questions du
 * catalogue, par étape, dans l'ordre du catalogue, moins celles que l'on a
 * choisi d'écarter du rapport. Ce qui est
 * facultatif — les trois synthèses, les études, la cause racine — n'apparaît
 * que renseigné.
 */
public record ClaimReport(String clientName, String claimNumber, String projectName, String ownerName,
                          LocalDate openedOn, LocalDate closedOn, String severity, String failureType,
                          List<Step> steps) {

    public ClaimReport {
        steps = List.copyOf(steps);
    }

    /** Une étape du rapport : son titre, et les blocs qu'elle porte dans l'ordre. */
    public record Step(String title, List<Block> blocks) {

        public Step {
            blocks = List.copyOf(blocks);
        }
    }

    /** Ce qu'un bloc peut être. Le moteur de mise en page en couvre la totalité. */
    public sealed interface Block permits Questions, Prose, Actions, Figures, Checks {
    }

    /** Les questions d'une étape, avec leur réponse ; une réponse vide se lit « Non renseigné ». */
    public record Questions(List<Answer> answers) implements Block {

        public Questions {
            answers = List.copyOf(answers);
        }
    }

    /** Un texte libre sous son intitulé — une synthèse, une cause racine. */
    public record Prose(String label, String text) implements Block {
    }

    /** Un tableau d'actions sous son intitulé. */
    public record Actions(String label, List<Action> lines) implements Block {

        public Actions {
            lines = List.copyOf(lines);
        }
    }

    /** Des schémas sous leur intitulé — arêtes d'Ishikawa, descentes de 5 pourquoi. */
    public record Figures(String label, List<Figure> figures) implements Block {

        public Figures {
            figures = List.copyOf(figures);
        }
    }

    /** Ce qui a été coché, en liste — les études rattachées à la phase Analyser. */
    public record Checks(String label, List<String> items) implements Block {

        public Checks {
            items = List.copyOf(items);
        }
    }

    /** Une question et sa réponse, déjà en clair. */
    public record Answer(String question, String answer) {
    }

    /** Les formes que le rapport sait tracer. */
    public enum FigureKind {
        /** L'arête de poisson : une épine, des branches par catégorie. */
        FISHBONE,
        /** La descente des 5 pourquoi : une échelle, du constat à la cause racine. */
        WHY_CHAIN
    }

    /**
     * Un schéma : sa forme, son énoncé, ses nœuds, et ses branches annoncées.
     *
     * <p>Les BRANCHES sont déclarées, et pas seulement déduites des nœuds. Une
     * arête ne montrait que les familles qui portaient au moins une cause, et
     * un diagramme 6M dont deux familles n'avaient rien se dessinait donc à
     * quatre branches : le lecteur ne pouvait pas distinguer une famille
     * explorée sans résultat d'une famille jamais ouverte. Sur un rapport qui
     * rend compte d'une analyse, ce sont deux affirmations différentes, et la
     * seconde est la plus grave.
     *
     * @param caption  l'énoncé qui ferme l'arête, ou le constat qui ouvre la descente
     * @param branches les familles à tracer, dans l'ordre de la méthode, même
     *                 celles qui ne portent aucune cause ; vide pour une figure
     *                 qui n'en déclare pas, et les familles sont alors déduites
     *                 des nœuds comme avant
     */
    public record Figure(FigureKind kind, String caption, List<Node> nodes, List<String> branches) {

        public Figure {
            nodes = List.copyOf(nodes);
            branches = List.copyOf(branches);
        }

        /** Une figure qui ne déclare pas ses branches : la descente des 5 pourquoi. */
        public Figure(FigureKind kind, String caption, List<Node> nodes) {
            this(kind, caption, nodes, List.of());
        }
    }

    /**
     * Un nœud de schéma.
     *
     * @param group la branche où le placer (catégorie d'Ishikawa), {@code "WHY"}
     *              pour un pourquoi d'une descente, {@code "ROOT"} pour la cause
     *              racine qui la conclut
     * @param label ce qui s'écrit dessus
     * @param depth 1 et au-delà : le NIVEAU dans une arête, l'ORDRE dans une descente
     */
    public record Node(String group, String label, int depth) {
    }

    /**
     * Une ligne d'actions, telle que le client la lit — les colonnes du registre
     * CAPA : intitulé, nature, criticité, statut, responsable, date de clôture.
     *
     * <p>Les mêmes colonnes pour le confinement et pour le plan d'amélioration :
     * un lecteur qui a appris à lire le premier tableau lit le second sans
     * réapprendre.
     */
    public record Action(String action, String type, String criticity, String responsible, String status,
                         LocalDate plannedOn, LocalDate doneOn, int percent) {
    }
}
