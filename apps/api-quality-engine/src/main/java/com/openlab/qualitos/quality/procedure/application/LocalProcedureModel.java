package com.openlab.qualitos.quality.procedure.application;

import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort.Draft;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort.Step;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort.TurtleContent;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCriteria;

import java.util.List;
import java.util.Locale;

/**
 * Le modèle de procédure générique de la maquette ({@code localModel}), proposé quand
 * l'IA ne répond pas : « Utiliser le modèle local à la place ». Gabarit fixe, sans IA,
 * à adapter à la main.
 */
public final class LocalProcedureModel {

    private LocalProcedureModel() {
    }

    public static Draft of(ProcedureCriteria f) {
        String x = f.subcategory().label().toLowerCase(Locale.FRENCH);
        String p = f.pilotFunction().label();
        String rf = f.referentials().isEmpty() ? "ISO 9001" : f.referentialsText();
        return new Draft(
                f.subcategory().label(),
                List.of("Cette procédure décrit la manière dont l’organisation met en œuvre « " + x + " » de façon maîtrisée, reproductible et conforme aux exigences applicables.",
                        "Elle précise les rôles, les étapes, les enregistrements et les indicateurs qui permettent de démontrer la maîtrise du processus."),
                List.of("Cette procédure s’applique à l’ensemble des activités de la catégorie « "
                        + f.category().label().toLowerCase(Locale.FRENCH) + " » relatives à " + x
                        + ", pour les sites et les équipes concernés. Secteur d’activité : "
                        + f.sector().label().toLowerCase(Locale.FRENCH) + "."),
                List.of(rf + " : exigences applicables au système de management",
                        "Exigences réglementaires et contractuelles à identifier par le pilote"),
                List.of(List.of("Processus", "Ensemble d’activités corrélées qui transforme des éléments d’entrée en éléments de sortie."),
                        List.of("Non-conformité", "Non-satisfaction d’une exigence."),
                        List.of("Enregistrement", "Document faisant état de résultats obtenus ou apportant la preuve d’une activité réalisée."),
                        List.of("Pilote", "Personne responsable de l’efficacité et de l’amélioration du processus.")),
                List.of(List.of(p, "Pilote le processus, approuve la procédure, suit les indicateurs et décide des actions d’amélioration."),
                        List.of("Opérateur ou équipe", "Réalise les activités et renseigne les enregistrements."),
                        List.of("Contrôleur", "Vérifie la conformité du résultat et déclare les écarts."),
                        List.of("Assistant qualité", "Classe les enregistrements et tient à jour la documentation.")),
                new TurtleContent(List.of("Demande ou déclencheur", "Exigences applicables"),
                        List.of("Résultat conforme", "Enregistrements complets"),
                        List.of("Équipe formée", "Équipements et outils", "Système d’information qualité"),
                        List.of("Présente procédure", "Instructions de travail"),
                        List.of("Compétences métier", "Habilitations à jour")),
                "Demande ou événement déclenchant l’activité",
                List.of(new Step("Recevoir et qualifier la demande", p, "action", 0,
                                "La demande est enregistrée puis analysée afin de vérifier qu’elle est complète et réalisable. Le pilote en confirme la prise en charge.",
                                "Demande", "Demande qualifiée", "Fiche de demande"),
                        new Step("Planifier les ressources et les échéances", p, "action", 0,
                                "Les ressources, les moyens et les délais nécessaires sont définis. Le plan d’exécution est communiqué aux équipes.",
                                "Demande qualifiée", "Plan d’exécution", "Plan"),
                        new Step("Réaliser l’activité", "Opérateur ou équipe", "action", 0,
                                "L’activité est réalisée conformément au plan et aux instructions de travail. Les données de suivi sont renseignées au fil de l’eau.",
                                "Plan d’exécution", "Résultat produit", "Fiche de suivi"),
                        new Step("Le résultat est-il conforme ?", "Contrôleur", "decision", 3,
                                "Le résultat est comparé aux critères d’acceptation. S’il n’est pas conforme, l’écart est déclaré et l’activité est reprise à l’étape de réalisation.",
                                "Résultat produit", "Décision de conformité", "Rapport de contrôle"),
                        new Step("Enregistrer et archiver", "Assistant qualité", "action", 0,
                                "Le dossier complet est vérifié puis classé selon les règles de conservation. Il reste accessible aux auditeurs.",
                                "Dossier complet", "Dossier archivé", "Dossier"),
                        new Step("Analyser les indicateurs et améliorer", p, "action", 0,
                                "Les indicateurs sont analysés à fréquence définie. Les actions d’amélioration décidées sont suivies jusqu’à leur clôture.",
                                "Indicateurs", "Actions d’amélioration", "Revue de processus")),
                List.of(List.of("Exigence mal comprise", "4", "3", "Revue de la demande avant lancement"),
                        List.of("Ressource indisponible", "3", "3", "Planification et suppléance"),
                        List.of("Écart non détecté", "5", "2", "Contrôle documenté"),
                        List.of("Enregistrement perdu", "3", "2", "Archivage centralisé")),
                List.of(List.of("Taux de conformité", "Éléments conformes / total", "À définir", "Mensuelle"),
                        List.of("Délai moyen de traitement", "Somme des délais / nombre de dossiers", "À définir", "Mensuelle")),
                List.of(List.of("Fiche de demande", p, "Système qualité", "3 ans"),
                        List.of("Fiche de suivi", "Opérateur ou équipe", "Système qualité", "3 ans"),
                        List.of("Rapport de contrôle", "Contrôleur", "Système qualité", "5 ans")),
                List.of("Instructions de travail associées", "Gabarits des fiches et rapports"),
                List.of("Modèle local générique, sans IA : à adapter à votre contexte (périmètre, durées de conservation, cibles)."));
    }
}
