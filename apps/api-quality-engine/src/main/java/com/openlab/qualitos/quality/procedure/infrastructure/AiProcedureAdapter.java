package com.openlab.qualitos.quality.procedure.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiOutputException;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort;
import com.openlab.qualitos.quality.procedure.application.ProcedurePrompts;
import com.openlab.qualitos.quality.procedure.domain.SectionType;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * La rédaction par la passerelle IA (§18.2 #4 ; fournisseur épinglé par client,
 * sans repli, ADR 0102). La réponse est VALIDÉE ici : un objet JSON de la forme
 * demandée par l'invite de la maquette, champ pour champ. Un champ de la mauvaise
 * forme (un objet là où l'on attend une liste, une liste là où l'on attend un
 * texte) fait refuser la réponse entière : on ne devine pas ce que le modèle voulait
 * dire.
 *
 * <p>Chaque appel demande à la passerelle une sortie contrainte par un schéma
 * ({@link ProcedureAiSchemas}) : un modèle local qui sait la respecter rend les clés
 * exactes. La lecture reste tolérante à la forme d'un nom de clé (espaces de
 * bord, casse, accents : le modèle écrit « références » pour {@code references}) et
 * ignore les clés inconnues ; deux clés qui se confondent une fois normalisées font
 * refuser la réponse. La rédaction reste stricte sur le fond : objet, domaine et étapes
 * exigés, largeur de chaque ligne de tableau, gravité et probabilité entières de 1 à 5,
 * activité nommée, nature d'étape {@code action} ou {@code decision}, retour « non »
 * entier entre 0 et le nombre d'étapes. Un autre champ absent vaut vide, comme dans la
 * maquette (un titre vide prend le libellé de la sous-catégorie). Une section réécrite
 * garde la lecture de la maquette pour ses étapes.
 *
 * <p>Une rédaction qui recopie une valeur d'exemple de l'invite
 * ({@link ProcedurePrompts#DRAFT_FORM} : « paragraphe rédigé », « deux phrases
 * rédigées »…) à la place où l'invite la montre est refusée : ce n'est pas un contenu,
 * c'est le gabarit. La comparaison porte sur la valeur entière, sans espaces de bord,
 * casse ni accents, jamais sur un extrait.
 *
 * <p>Les erreurs de la passerelle (indisponible, refus, débit) remontent telles
 * quelles : elles ont leur statut HTTP commun.
 */
public class AiProcedureAdapter implements ProcedureAiPort {

    static final int DRAFT_TOKENS = 8000;
    static final int SECTION_TOKENS = 3000;
    static final String UNUSABLE = "Réponse non exploitable.";
    private static final JsonNode EMPTY = JsonNodeFactory.instance.arrayNode();
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private final AiGatewayClient ai;
    private final ObjectMapper mapper;

    public AiProcedureAdapter(AiGatewayClient ai, ObjectMapper mapper) {
        this.ai = ai;
        this.mapper = mapper;
    }

    @Override
    public Draft draft(String systemPrompt, String userPrompt, int minSteps, List<String> allowedReferences) {
        JsonNode o = parse(ai.complete(systemPrompt, userPrompt, DRAFT_TOKENS,
                ProcedureAiSchemas.draft(minSteps, allowedReferences)).text());
        JsonNode t = o.path("tortue");
        if (!t.isMissingNode() && !t.isNull() && !t.isObject()) {
            throw new ProcedureAiOutputException(UNUSABLE);
        }
        Draft d = new Draft(text(o, "titre"), strings(o, "objet"), strings(o, "domaine"), strings(o, "references"),
                rows(o, "definitions", 2), rows(o, "responsabilites", 2), turtle(t), text(o, "declencheur"),
                strictSteps(o, "etapes"), rows(o, "risques", 4), rows(o, "indicateurs", 4),
                rows(o, "enregistrements", 4), strings(o, "documents"), strings(o, "notes"));
        if (blank(d.objet()) || blank(d.domaine()) || d.etapes().isEmpty()) {
            throw new ProcedureAiOutputException(UNUSABLE);
        }
        for (List<String> r : d.risques()) {
            score(r.get(1));
            score(r.get(2));
        }
        rejectTemplateEcho(o, "", templateValues());
        return d;
    }

    @Override
    public Section section(String systemPrompt, String userPrompt, SectionType type) {
        JsonNode o = parse(ai.complete(systemPrompt, userPrompt, SECTION_TOKENS, ProcedureAiSchemas.section(type))
                .text());
        String declencheur = o.has("declencheur") ? text(o, "declencheur") : text(o, "decl");
        return new Section(text(o, "titre"), text(o, "type"), strings(o, "paras"), strings(o, "items"),
                strings(o, "cols"), rows(o, "rows", 0), declencheur, steps(o, "steps"), turtle(o));
    }

    /**
     * Comme {@code parseJ} de la maquette : sans clôtures de code, du premier « { » au
     * dernier « } » ; puis les clés ramenées à leur forme canonique ({@link #key}).
     */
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
            return normalized(node);
        } catch (JsonProcessingException e) {
            throw new ProcedureAiOutputException(UNUSABLE, e);
        }
    }

    /**
     * Les clés de chaque objet, à toute profondeur, sous leur forme canonique. Deux clés
     * qui se confondent alors (« titre » et « Titre ») font refuser la réponse : on ne
     * choisit pas entre elles.
     */
    private static JsonNode normalized(JsonNode n) {
        if (n.isObject()) {
            ObjectNode out = JsonNodeFactory.instance.objectNode();
            for (Map.Entry<String, JsonNode> e : n.properties()) {
                String k = key(e.getKey());
                if (out.has(k)) {
                    throw new ProcedureAiOutputException(UNUSABLE);
                }
                out.set(k, normalized(e.getValue()));
            }
            return out;
        }
        if (n.isArray()) {
            ArrayNode out = JsonNodeFactory.instance.arrayNode();
            n.forEach(c -> out.add(normalized(c)));
            return out;
        }
        return n;
    }

    /**
     * Les valeurs d'exemple de la forme demandée, par place : {@code objet},
     * {@code definitions#1} (deuxième cellule d'une définition), {@code etapes.description}…
     * Les valeurs vides, les nombres (« 3 ») et la nature d'étape (« action ») n'en sont
     * pas : ce sont des valeurs admises.
     */
    static Map<String, Map<String, String>> templateValues() {
        return templateValues(ProcedurePrompts.DRAFT_FORM);
    }

    static Map<String, Map<String, String>> templateValues(String form) {
        try {
            Map<String, Map<String, String>> out = new LinkedHashMap<>();
            collect(new ObjectMapper().readTree(form), "", out);
            return out;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Forme de l'invite illisible", e);
        }
    }

    private static void collect(JsonNode n, String path, Map<String, Map<String, String>> out) {
        walk(n, path, (p, v) -> {
            if (!v.isBlank() && !DIGITS.matcher(v.strip()).matches() && !p.endsWith(".type")) {
                out.computeIfAbsent(p, k -> new HashMap<>()).put(key(v), v);
            }
        });
    }

    /** Refuse la première valeur de la réponse égale à une valeur d'exemple de sa place. */
    private static void rejectTemplateEcho(JsonNode o, String root, Map<String, Map<String, String>> markers) {
        walk(o, root, (p, v) -> {
            String hit = markers.getOrDefault(p, Map.of()).get(key(v));
            if (hit != null) {
                throw new ProcedureAiOutputException("Réponse non exploitable : le modèle a recopié le gabarit "
                        + "de l'invite (« " + hit + " », champ " + p + ").");
            }
        });
    }

    /** Chaque texte d'un arbre JSON avec sa place : clés jointes par « . », colonne d'une ligne après « # ». */
    private static void walk(JsonNode n, String path, java.util.function.BiConsumer<String, String> visit) {
        if (n.isObject()) {
            for (Map.Entry<String, JsonNode> e : n.properties()) {
                walk(e.getValue(), path.isEmpty() ? e.getKey() : path + "." + e.getKey(), visit);
            }
        } else if (n.isArray()) {
            for (JsonNode c : n) {
                if (c.isArray()) {
                    for (int i = 0; i < c.size(); i++) {
                        walk(c.get(i), path + "#" + i, visit);
                    }
                } else {
                    walk(c, path, visit);
                }
            }
        } else if (n.isTextual()) {
            visit.accept(path, n.asText());
        }
    }

    /** Sans espaces de bord, en minuscules, sans accents : « Références » devient {@code references}. */
    static String key(String raw) {
        String d = Normalizer.normalize(raw.strip(), Normalizer.Form.NFD);
        return MARKS.matcher(d).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private static TurtleContent turtle(JsonNode t) {
        if (t == null || t.isMissingNode() || t.isNull()) {
            return null;
        }
        return new TurtleContent(strings(t, "entrees"), strings(t, "sorties"), strings(t, "ressources"),
                strings(t, "methodes"), strings(t, "competences"));
    }

    /** Les étapes d'une section, lues comme dans la maquette. */
    private static List<Step> steps(JsonNode o, String field) {
        List<Step> out = new ArrayList<>();
        for (JsonNode s : objects(o, field)) {
            out.add(new Step(text(s, "activite"), text(s, "responsable"), text(s, "type"), number(s.path("non")),
                    text(s, "description"), text(s, "entree"), text(s, "sortie"), text(s, "enregistrement")));
        }
        return out;
    }

    /**
     * Les étapes d'une rédaction : une activité nommée, une nature {@code action} ou
     * {@code decision} (absente : action, comme dans la maquette), un retour « non »
     * entier compris entre 0 et le nombre d'étapes.
     */
    private static List<Step> strictSteps(JsonNode o, String field) {
        List<JsonNode> a = objects(o, field);
        List<Step> out = new ArrayList<>();
        for (JsonNode s : a) {
            String activite = text(s, "activite");
            int non = integer(s.path("non"));
            if (activite.isBlank() || non < 0 || non > a.size()) {
                throw new ProcedureAiOutputException(UNUSABLE);
            }
            out.add(new Step(activite, text(s, "responsable"), kind(text(s, "type")), non, text(s, "description"),
                    text(s, "entree"), text(s, "sortie"), text(s, "enregistrement")));
        }
        return out;
    }

    private static List<JsonNode> objects(JsonNode o, String field) {
        List<JsonNode> out = new ArrayList<>();
        for (JsonNode s : array(o, field)) {
            if (!s.isObject()) {
                throw new ProcedureAiOutputException(UNUSABLE);
            }
            out.add(s);
        }
        return out;
    }

    /** La nature d'une étape, sa forme tolérée comme celle d'une clé (« Décision ») ; toute autre valeur est refusée. */
    private static String kind(String raw) {
        String k = key(raw);
        if (k.isEmpty() || "action".equals(k)) {
            return "action";
        }
        if ("decision".equals(k)) {
            return "decision";
        }
        throw new ProcedureAiOutputException(UNUSABLE);
    }

    /** Les lignes d'un tableau ; {@code width} positif impose leur nombre de cellules. */
    private static List<List<String>> rows(JsonNode o, String field, int width) {
        JsonNode a = array(o, field);
        List<List<String>> out = new ArrayList<>();
        for (JsonNode r : a) {
            if (!r.isArray() || (width > 0 && r.size() != width)) {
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

    private static boolean blank(List<String> paragraphs) {
        return paragraphs.stream().allMatch(String::isBlank);
    }

    /** Une note de risque : un entier de 1 à 5 (« 3 » comme 3). */
    private static void score(String cell) {
        int v;
        try {
            v = Integer.parseInt(cell.strip());
        } catch (NumberFormatException e) {
            throw new ProcedureAiOutputException(UNUSABLE, e);
        }
        if (v < 1 || v > 5) {
            throw new ProcedureAiOutputException(UNUSABLE);
        }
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

    /**
     * Le retour « non » d'une étape rédigée : absent, 0 ; un entier, ou un texte qui en est un
     * (« 2 »). Un décimal, un booléen ou un autre texte font refuser la réponse : on ne
     * devine pas l'étape de retour.
     */
    private static int integer(JsonNode v) {
        if (v.isMissingNode() || v.isNull()) {
            return 0;
        }
        if (v.isIntegralNumber() && v.canConvertToInt()) {
            return v.intValue();
        }
        if (v.isTextual()) {
            try {
                return Integer.parseInt(v.asText().strip());
            } catch (NumberFormatException e) {
                throw new ProcedureAiOutputException(UNUSABLE, e);
            }
        }
        throw new ProcedureAiOutputException(UNUSABLE);
    }
}
