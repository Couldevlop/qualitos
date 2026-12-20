package com.openlab.qualitos.quality.procedure.application;

import com.openlab.qualitos.quality.procedure.domain.SectionType;

import java.util.List;

/**
 * La rédaction par l'IA. L'adaptateur passe par la passerelle {@code AiGatewayClient}
 * (§18.2 #4, routage par client sans repli, ADR 0102) et VALIDE la réponse : un JSON
 * qui ne suit pas la forme demandée est refusé ({@link ProcedureAiOutputException}).
 */
public interface ProcedureAiPort {

    /**
     * Une procédure rédigée.
     *
     * @param minSteps          le moins d'étapes que l'invite demande ; borne la sortie contrainte
     * @param allowedReferences les seules références admises (libellés des référentiels
     *                          cochés, sinon ISO 9001) ; contraignent la sortie de même
     */
    Draft draft(String systemPrompt, String userPrompt, int minSteps, List<String> allowedReferences);

    /**
     * Une section rédigée.
     *
     * @param type la nature imposée (réécriture d'une section) ; {@code null} pour une
     *             section ajoutée, texte, liste ou tableau au choix de l'IA
     */
    Section section(String systemPrompt, String userPrompt, SectionType type);

    /** Le contenu d'une procédure, champ pour champ comme le JSON demandé par la maquette. */
    record Draft(String titre, List<String> objet, List<String> domaine, List<String> references,
                 List<List<String>> definitions, List<List<String>> responsabilites, TurtleContent tortue,
                 String declencheur, List<Step> etapes, List<List<String>> risques,
                 List<List<String>> indicateurs, List<List<String>> enregistrements,
                 List<String> documents, List<String> notes) {
    }

    record Step(String activite, String responsable, String type, int non, String description,
                String entree, String sortie, String enregistrement) {
    }

    record TurtleContent(List<String> entrees, List<String> sorties, List<String> ressources,
                         List<String> methodes, List<String> competences) {
    }

    /** Une section rendue par l'IA ; seuls les champs de sa nature sont lus. */
    record Section(String titre, String type, List<String> paras, List<String> items, List<String> cols,
                   List<List<String>> rows, String declencheur, List<Step> steps, TurtleContent turtle) {
    }
}
