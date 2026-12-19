package com.openlab.qualitos.quality.procedure.infrastructure;

import com.openlab.qualitos.quality.procedure.domain.ProcedureSection;
import com.openlab.qualitos.quality.procedure.domain.ProcedureText;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Le schéma JSON de la procédure rédigée, transmis à la passerelle IA
 * ({@code response_format}) pour qu'un modèle local contraigne sa sortie à la forme
 * que lit {@link AiProcedureAdapter} : mêmes clés que l'invite, mêmes largeurs de ligne
 * que les tableaux de {@code ProcedureDraftMapper}.
 *
 * <p>Les bornes viennent de l'invite (1 à 2 paragraphes pour l'objet et le domaine, 4 à
 * 6 définitions, 4 à 6 risques notés de 1 à 5, 3 à 5 indicateurs) et du domaine
 * ({@link ProcedureText#MAX_ITEMS}, {@link ProcedureSection#MAX_STEPS},
 * {@link ProcedureText#TITLE}). L'ordre des propriétés est celui de l'invite : la grammaire
 * fait rédiger les champs dans cet ordre. Sans borne, le modèle local mesuré répétait des chaînes
 * vides jusqu'à la limite de jetons. Pas de {@code maxLength} sur les textes longs : le
 * convertisseur de grammaire d'Ollama refuse le schéma dès {@code maxLength} 2000 ; le
 * domaine borne ces longueurs à la lecture.
 */
final class ProcedureDraftSchema {

    static final Map<String, Object> DRAFT = draft();

    private ProcedureDraftSchema() {
    }

    private static Map<String, Object> draft() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("titre", text(ProcedureText.TITLE));
        props.put("objet", array(text(0), 1, 2));
        props.put("domaine", array(text(0), 1, 2));
        props.put("references", array(text(0), 1, ProcedureText.MAX_ITEMS));
        props.put("definitions", array(row(2), 4, 6));
        props.put("responsabilites", array(row(2), 1, ProcedureText.MAX_ITEMS));
        Map<String, Object> turtle = new LinkedHashMap<>();
        for (String k : List.of("entrees", "sorties", "ressources", "methodes", "competences")) {
            turtle.put(k, array(text(0), 1, ProcedureText.MAX_ITEMS));
        }
        props.put("tortue", object(turtle));
        props.put("declencheur", text(0));
        Map<String, Object> step = new LinkedHashMap<>();
        step.put("activite", text(0));
        step.put("responsable", text(0));
        step.put("type", Map.of("type", "string", "enum", List.of("action", "decision")));
        step.put("non", Map.of("type", "integer", "minimum", 0, "maximum", ProcedureSection.MAX_STEPS));
        step.put("description", text(0));
        step.put("entree", text(0));
        step.put("sortie", text(0));
        step.put("enregistrement", text(0));
        props.put("etapes", array(object(step), 1, ProcedureSection.MAX_STEPS));
        Map<String, Object> score = Map.of("type", "string", "enum", List.of("1", "2", "3", "4", "5"));
        Map<String, Object> risk = new LinkedHashMap<>();
        risk.put("type", "array");
        risk.put("prefixItems", List.of(text(0), score, score, text(0)));
        risk.put("minItems", 4);
        risk.put("maxItems", 4);
        props.put("risques", array(risk, 4, 6));
        props.put("indicateurs", array(row(4), 3, 5));
        props.put("enregistrements", array(row(4), 1, ProcedureText.MAX_ITEMS));
        props.put("documents", array(text(0), 1, ProcedureText.MAX_ITEMS));
        props.put("notes", array(text(0), 1, ProcedureText.MAX_ITEMS));
        return object(props);
    }

    private static Map<String, Object> object(Map<String, Object> props) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("type", "object");
        o.put("properties", Collections.unmodifiableMap(new LinkedHashMap<>(props)));
        o.put("required", List.copyOf(props.keySet()));
        return Collections.unmodifiableMap(o);
    }

    private static Map<String, Object> array(Map<String, Object> items, int min, int max) {
        return Map.of("type", "array", "items", items, "minItems", min, "maxItems", max);
    }

    private static Map<String, Object> row(int width) {
        return array(text(0), width, width);
    }

    /** Un texte non vide ; {@code max} > 0 le borne aussi (seulement pour les textes courts). */
    private static Map<String, Object> text(int max) {
        return max > 0 ? Map.of("type", "string", "minLength", 1, "maxLength", max)
                : Map.of("type", "string", "minLength", 1);
    }
}
