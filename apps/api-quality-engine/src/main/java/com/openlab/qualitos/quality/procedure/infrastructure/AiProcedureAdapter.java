package com.openlab.qualitos.quality.procedure.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiOutputException;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort;

import java.util.ArrayList;
import java.util.List;

/**
 * La rédaction par la passerelle IA (§18.2 #4 ; fournisseur épinglé par client,
 * sans repli, ADR 0102). La réponse est VALIDÉE ici : un objet JSON de la forme
 * demandée par l'invite de la maquette, champ pour champ. Un champ de la mauvaise
 * forme (un objet là où l'on attend une liste, une liste là où l'on attend un
 * texte) fait refuser la réponse entière : on ne devine pas ce que le modèle voulait
 * dire. Un champ absent vaut vide, comme dans la maquette.
 *
 * <p>Les erreurs de la passerelle (indisponible, refus, débit) remontent telles
 * quelles : elles ont leur statut HTTP commun.
 */
public class AiProcedureAdapter implements ProcedureAiPort {

    static final int DRAFT_TOKENS = 8000;
    static final int SECTION_TOKENS = 3000;
    static final String UNUSABLE = "Réponse non exploitable.";
    private static final JsonNode EMPTY = JsonNodeFactory.instance.arrayNode();

    private final AiGatewayClient ai;
    private final ObjectMapper mapper;

    public AiProcedureAdapter(AiGatewayClient ai, ObjectMapper mapper) {
        this.ai = ai;
        this.mapper = mapper;
    }

    @Override
    public Draft draft(String systemPrompt, String userPrompt) {
        JsonNode o = parse(ai.complete(systemPrompt, userPrompt, DRAFT_TOKENS).text());
        JsonNode t = o.path("tortue");
        if (!t.isMissingNode() && !t.isNull() && !t.isObject()) {
            throw new ProcedureAiOutputException(UNUSABLE);
        }
        return new Draft(text(o, "titre"), strings(o, "objet"), strings(o, "domaine"), strings(o, "references"),
                rows(o, "definitions"), rows(o, "responsabilites"), turtle(t), text(o, "declencheur"),
                steps(o, "etapes"), rows(o, "risques"), rows(o, "indicateurs"), rows(o, "enregistrements"),
                strings(o, "documents"), strings(o, "notes"));
    }

    @Override
    public Section section(String systemPrompt, String userPrompt) {
        JsonNode o = parse(ai.complete(systemPrompt, userPrompt, SECTION_TOKENS).text());
        String declencheur = o.has("declencheur") ? text(o, "declencheur") : text(o, "decl");
        return new Section(text(o, "titre"), text(o, "type"), strings(o, "paras"), strings(o, "items"),
                strings(o, "cols"), rows(o, "rows"), declencheur, steps(o, "steps"), turtle(o));
    }

    /** Comme {@code parseJ} de la maquette : sans clôtures de code, du premier « { » au dernier « } ». */
    JsonNode parse(String raw) {
        String t = raw == null ? "" : raw.replace("```json", "").replace("```", "");
        int a = t.indexOf('{');
        int b = t.lastIndexOf('}');
        if (a < 0 || b < a) {
            throw new ProcedureAiOutputException(UNUSABLE);
        }
        try {
            JsonNode node = mapper.readTree(t.substring(a, b + 1));
            if (node == null || !node.isObject()) {
                throw new ProcedureAiOutputException(UNUSABLE);
            }
            return node;
        } catch (JsonProcessingException e) {
            throw new ProcedureAiOutputException(UNUSABLE, e);
        }
    }

    private static TurtleContent turtle(JsonNode t) {
        if (t == null || t.isMissingNode() || t.isNull()) {
            return null;
        }
        return new TurtleContent(strings(t, "entrees"), strings(t, "sorties"), strings(t, "ressources"),
                strings(t, "methodes"), strings(t, "competences"));
    }

    private static List<Step> steps(JsonNode o, String field) {
        JsonNode a = array(o, field);
        List<Step> out = new ArrayList<>();
        for (JsonNode s : a) {
            if (!s.isObject()) {
                throw new ProcedureAiOutputException(UNUSABLE);
            }
            out.add(new Step(text(s, "activite"), text(s, "responsable"), text(s, "type"), number(s.path("non")),
                    text(s, "description"), text(s, "entree"), text(s, "sortie"), text(s, "enregistrement")));
        }
        return out;
    }

    private static List<List<String>> rows(JsonNode o, String field) {
        JsonNode a = array(o, field);
        List<List<String>> out = new ArrayList<>();
        for (JsonNode r : a) {
            if (!r.isArray()) {
                throw new ProcedureAiOutputException(UNUSABLE);
            }
            List<String> cells = new ArrayList<>();
            for (JsonNode c : r) {
                cells.add(scalar(c));
            }
            out.add(cells);
        }
        return out;
    }

    private static List<String> strings(JsonNode o, String field) {
        JsonNode a = array(o, field);
        List<String> out = new ArrayList<>();
        for (JsonNode c : a) {
            out.add(scalar(c));
        }
        return out;
    }

    private static JsonNode array(JsonNode o, String field) {
        JsonNode a = o.path(field);
        if (a.isMissingNode() || a.isNull()) {
            return EMPTY;
        }
        if (!a.isArray()) {
            throw new ProcedureAiOutputException(UNUSABLE);
        }
        return a;
    }

    private static String text(JsonNode o, String field) {
        JsonNode v = o.path(field);
        return v.isMissingNode() || v.isNull() ? "" : scalar(v);
    }

    /** Un texte ou un nombre (« 3 » comme 3) ; tout autre nœud rend la réponse inexploitable. */
    private static String scalar(JsonNode v) {
        if (v.isNull()) {
            return "";
        }
        if (v.isTextual() || v.isNumber() || v.isBoolean()) {
            return v.asText();
        }
        throw new ProcedureAiOutputException(UNUSABLE);
    }

    /** {@code +x.non||0} de la maquette : un nombre, ou un texte qui en est un ; sinon 0. */
    private static int number(JsonNode v) {
        if (v.isNumber()) {
            return (int) Math.round(v.asDouble());
        }
        if (v.isTextual()) {
            try {
                return (int) Math.round(Double.parseDouble(v.asText().trim()));
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }
}
