package com.openlab.qualitos.quality.procedure.application;

import com.openlab.qualitos.quality.procedure.domain.ProcedureLanguage;

import java.util.List;

/**
 * Ce qu'il faut pour mettre une procédure en page, et rien d'autre : des textes et
 * des listes déjà résolus (libellés, numéros, tableaux de l'historique et des
 * signatures). Le rendu ne relit ni l'agrégat ni la base ; il ne peut donc pas
 * imprimer autre chose que ce que le service lui confie.
 *
 * <p>{@code kind} vaut TEXT, LIST, TABLE, STEPS, TURTLE ou ORG. L'historique des
 * révisions et le tableau d'approbation arrivent en TABLE, colonnes et lignes
 * remplies. Une liste absente ({@code null}) vaut une liste vide.
 *
 * @param pilote        fonction du pilote, suivie de son nom quand il est connu
 * @param pilotFunction fonction seule, racine de l'organigramme
 * @param contentHash   empreinte SHA-256 du contenu, imprimée en pied de document
 * @param language      langue des textes fixes ; absente, le français
 */
public record RenderableProcedure(String organisation, String titre, String code, String version,
                                  String statusLabel, boolean approved, String dateApplication,
                                  String pilote, String redacteur, String pilotFunction,
                                  List<Section> sections, String contentHash, ProcedureLanguage language) {

    public RenderableProcedure {
        language = language == null ? ProcedureLanguage.FR : language;
    }

    /** Une section numérotée du document. */
    public record Section(String number, String titre, String kind, List<String> paras, List<String> items,
                          List<String> cols, List<List<String>> rows, String declencheur, List<Step> steps,
                          Turtle turtle) {}

    /** Une étape ; une décision renvoie, en cas de réponse négative, à l'étape {@code non} (à partir de 1). */
    public record Step(String activite, String responsable, boolean decision, int non, String description,
                       String entree, String sortie, String enregistrement) {}

    /** Le diagramme tortue ; les indicateurs sont repris de la section des indicateurs. */
    public record Turtle(List<String> entrees, List<String> sorties, List<String> ressources,
                         List<String> methodes, List<String> competences, List<String> indicateurs) {}
}
