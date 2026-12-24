package com.openlab.qualitos.quality.procedure.infrastructure.render;

import com.openlab.qualitos.quality.procedure.application.RenderableProcedure;
import com.openlab.qualitos.quality.procedure.application.RenderableProcedure.Section;
import com.openlab.qualitos.quality.procedure.application.RenderableProcedure.Step;
import com.openlab.qualitos.quality.procedure.application.RenderableProcedure.Turtle;

import java.util.List;

/** Une procédure réaliste : neuf étapes sur huit fonctions, une décision qui reboucle, des guillemets français. */
final class ProcedureFixtures {

    static final String HASH = "0123456789abcdef".repeat(4);

    private ProcedureFixtures() {
    }

    static Step step(String activite, String responsable, boolean decision, int non) {
        return new Step(activite, responsable, decision, non,
                "Description de \u00ab " + activite + " \u00bb. Deuxi\u00e8me phrase.", "Entr\u00e9e", "Sortie",
                "Enregistrement");
    }

    static List<Step> steps() {
        return List.of(
                step("Recevoir et qualifier la demande", "Responsable qualit\u00e9", false, 0),
                step("Planifier les ressources", "Planificateur", false, 0),
                step("R\u00e9aliser l\u2019activit\u00e9", "Op\u00e9rateur", false, 0),
                step("Le r\u00e9sultat est-il conforme ?", "Contr\u00f4leur", true, 3),
                step("Archiver le dossier", "Assistant qualit\u00e9", false, 0),
                step("\u00c9talonner les moyens", "M\u00e9trologue", false, 0),
                step("Auditer le processus", "Auditeur interne", false, 0),
                step("Revoir les objectifs", "Directeur g\u00e9n\u00e9ral", false, 0),
                step("Am\u00e9liorer", "Responsable qualit\u00e9", false, 0));
    }

    static Section text(String number, String titre, String... paras) {
        return new Section(number, titre, "TEXT", List.of(paras), null, null, null, null, null, null);
    }

    static Section table(String number, String titre, List<String> cols, List<List<String>> rows) {
        return new Section(number, titre, "TABLE", null, null, cols, rows, null, null, null);
    }

    static Section stepsSection(String number, String declencheur, List<Step> steps) {
        return new Section(number, "Description du processus", "STEPS", null, null, null, null, declencheur, steps,
                null);
    }

    static Section turtle(String number, Turtle t) {
        return new Section(number, "Diagramme tortue du processus", "TURTLE", null, null, null, null, null, null, t);
    }

    static Section org(String number) {
        return new Section(number, "Organigramme fonctionnel du processus", "ORG", null, null, null, null, null, null,
                null);
    }

    static List<Section> sections() {
        return List.of(
                text("1", "Objet", "Cette proc\u00e9dure d\u00e9crit \u00ab la ma\u00eetrise \u00bb des \u00e9carts \u2713."),
                new Section("2", "R\u00e9f\u00e9rences", "LIST", null, List.of("ISO 9001 : exigences"), null, null, null,
                        null, null),
                table("3", "D\u00e9finitions et abr\u00e9viations", List.of("Terme", "D\u00e9finition"),
                        List.of(List.of("NC", "Non-conformit\u00e9"))),
                table("4", "Risques et opportunit\u00e9s",
                        List.of("Risque", "Gravit\u00e9 (1-5)", "Probabilit\u00e9 (1-5)", "Ma\u00eetrise"),
                        List.of(List.of("\u00c9cart non d\u00e9tect\u00e9", "5", "3", "Contr\u00f4le document\u00e9"))),
                org("5"),
                turtle("6", new Turtle(List.of("Demande"), List.of("Produit conforme"), List.of("\u00c9quipe form\u00e9e"),
                        List.of("Pr\u00e9sente proc\u00e9dure"), List.of("Habilitations"), List.of("Taux de conformit\u00e9"))),
                stepsSection("7", "R\u00e9ception d\u2019une demande", steps()),
                table("8", "Historique des r\u00e9visions", List.of("Version", "Date", "Nature de la modification", "Auteur"),
                        List.of(List.of("0.1", "18/12/2026", "Cr\u00e9ation", "Jean Martin"))),
                table("9", "Approbation", List.of("Fonction", "Nom", "\u00c9tat", "Date et empreinte"),
                        List.of(List.of("Pilote \u00b7 Responsable qualit\u00e9", "Marie Curie", "Non demand\u00e9", "\u2014"))));
    }

    static RenderableProcedure with(List<Section> sections, boolean approved) {
        return new RenderableProcedure("Usine \u00c9ole", "Ma\u00eetrise des non-conformit\u00e9s", "PR-QUA-001",
                approved ? "1.0" : "0.1", approved ? "Approuv\u00e9" : "Brouillon", approved, "\u00c0 d\u00e9finir",
                "Responsable qualit\u00e9 \u2014 Marie Curie", "Jean Martin", "Responsable qualit\u00e9", sections, HASH,
                null);
    }

    static RenderableProcedure sample(boolean approved) {
        return with(sections(), approved);
    }
}
