package com.openlab.qualitos.quality.procedure.infrastructure;

import com.openlab.qualitos.quality.procedure.domain.ProcedureSection;
import com.openlab.qualitos.quality.procedure.domain.ProcedureText;
import com.openlab.qualitos.quality.procedure.domain.SectionType;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Les schémas JSON transmis à la passerelle IA ({@code response_format}) pour qu'un
 * modèle local contraigne sa sortie à la forme que lit {@link AiProcedureAdapter} :
 * mêmes clés que les invites, mêmes largeurs de ligne que les tableaux de
 * {@code ProcedureDraftMapper}.
 *
 * <p>Les bornes viennent des invites (1 à 2 paragraphes pour l'objet et le domaine, 4 à
 * 6 définitions, 4 à 6 risques notés de 1 à 5, 3 à 5 indicateurs, le nombre d'étapes du
 * niveau de détail) et du domaine ({@link ProcedureText#MAX_ITEMS},
 * {@link ProcedureSection#MAX_STEPS}, {@link ProcedureSection#MAX_COLS},
 * {@link ProcedureText#TITLE}). Sans borne, le modèle local mesuré répétait des chaînes
 * vides jusqu'à la limite de jetons. Pas de {@code maxLength} sur les textes longs : le
 * convertisseur de grammaire d'Ollama refuse le schéma dès {@code maxLength} 2000 ; le
 * domaine borne ces longueurs à la lecture. L'ordre des propriétés est celui des
 * invites : la grammaire fait rédiger les champs dans cet ordre.
 */
final class ProcedureAiSchemas {

    private static final List<String> TURTLE_KEYS =
            List.of("entrees", "sorties", "ressources", "methodes", "competences");

    private ProcedureAiSchemas() {
    }

    /**
     * Le schéma d'une procédure rédigée. Un schéma JSON ne sait pas lier le retour « non »
     * d'une étape au nombre d'étapes, que la lecture exige ({@code 0 ≤ non ≤ n}) : les
     * étapes sont donc au moins {@code minSteps}, et « non » au plus {@code minSteps}.
     * Un retour « non » conforme au schéma passe alors toujours la lecture. Il ne sait
     * pas davantage lier ce retour au rang de l'étape qui le porte : qu'il renvoie à une
     * étape ANTÉRIEURE ({@code 1 ≤ non < rang}) se contrôle dans le domaine, après lecture
     * ({@code AiDraftReview}).
     *
     * <p>Chaque référence est l'un des libellés admis ({@code enum}), et il y en a au plus
     * autant que de libellés : sans cette borne, un modèle contraint à une seule valeur
     * pourrait la répéter jusqu'à la limite de jetons. Les doublons s'écartent à la
     * lecture.
     *
     * @param minSteps          le moins d'étapes que demande l'invite, de 1 à {@link ProcedureSection#MAX_STEPS}
     * @param allowedReferences les libellés admis en référence, au moins un
     */
    static Map<String, Object> draft(int minSteps, List<String> allowedReferences) {
        if (minSteps < 1 || minSteps > ProcedureSection.MAX_STEPS) {
            throw new IllegalArgumentException("minSteps hors bornes : " + minSteps);
        }
        if (allowedReferences == null || allowedReferences.isEmpty()) {
            throw new IllegalArgumentException("Au moins une référence admise est attendue.");
        }
        List<String> refs = List.copyOf(new java.util.LinkedHashSet<>(allowedReferences));
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("titre", text(ProcedureText.TITLE));
        props.put("objet", array(text(0), 1, 2));
        props.put("domaine", array(text(0), 1, 2));
        props.put("references", array(Map.of("type", "string", "enum", refs), 1, refs.size()));
        props.put("definitions", array(row(2), 4, 6));
        props.put("responsabilites", array(row(2), 1, ProcedureText.MAX_ITEMS));
        props.put("tortue", object(turtle()));
        props.put("declencheur", text(0));
        props.put("etapes", array(step(minSteps), minSteps, ProcedureSection.MAX_STEPS));
        Map<String, Object> score = Map.of("type", "string", "enum", List.of("1", "2", "3", "4", "5"));
        Map<String, Object> risk = new LinkedHashMap<>();
        risk.put("type", "array");
        risk.put("prefixItems", List.of(text(0), score, score, text(0)));
        risk.put("minItems", 4);
        risk.put("maxItems", 4);
        props.put("risques", array(Collections.unmodifiableMap(risk), 4, 6));
        props.put("indicateurs", array(row(4), 3, 5));
        props.put("enregistrements", array(row(4), 1, ProcedureText.MAX_ITEMS));
        props.put("documents", texts());
        props.put("notes", texts());
        return object(props);
    }

    /**
     * Le schéma d'une section, aux clés que montre {@code ProcedureJson} pour la réécrire :
     * titre, type, puis les seuls champs de sa nature. Sans nature imposée (section
     * ajoutée), l'une des trois que propose l'invite : texte, liste ou tableau.
     */
    static Map<String, Object> section(SectionType type) {
        if (type == null) {
            return Map.of("anyOf", List.of(section(SectionType.TEXT), section(SectionType.LIST),
                    section(SectionType.TABLE)));
        }
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("titre", text(ProcedureText.TITLE));
        props.put("type", Map.of("type", "string", "enum", List.of(type.json())));
        switch (type) {
            case TEXT -> props.put("paras", texts());
            case LIST -> props.put("items", texts());
            case TABLE -> {
                props.put("cols", array(text(0), 1, ProcedureSection.MAX_COLS));
                props.put("rows", array(array(text(0), 1, ProcedureSection.MAX_COLS), 1, ProcedureText.MAX_ITEMS));
            }
            case STEPS -> {
                props.put("declencheur", text(0));
                props.put("steps", array(step(ProcedureSection.MAX_STEPS), 1, ProcedureSection.MAX_STEPS));
            }
            case TURTLE -> props.putAll(turtle());
            default -> throw new IllegalArgumentException("Section non rédigée par l'IA : " + type);
        }
        return object(props);
    }

    private static Map<String, Object> turtle() {
        Map<String, Object> t = new LinkedHashMap<>();
        for (String k : TURTLE_KEYS) {
            t.put(k, texts());
        }
        return t;
    }

    private static Map<String, Object> step(int maxReturn) {
        Map<String, Object> step = new LinkedHashMap<>();
        step.put("activite", text(0));
        step.put("responsable", text(0));
        step.put("type", Map.of("type", "string", "enum", List.of("action", "decision")));
        step.put("non", Map.of("type", "integer", "minimum", 0, "maximum", maxReturn));
        step.put("description", text(0));
        step.put("entree", text(0));
        step.put("sortie", text(0));
        step.put("enregistrement", text(0));
        return object(step);
    }

    private static Map<String, Object> object(Map<String, Object> props) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("type", "object");
        o.put("properties", Collections.unmodifiableMap(new LinkedHashMap<>(props)));
        o.put("required", List.copyOf(props.keySet()));
        return Collections.unmodifiableMap(o);
    }

    private static Map<String, Object> texts() {
        return array(text(0), 1, ProcedureText.MAX_ITEMS);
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
