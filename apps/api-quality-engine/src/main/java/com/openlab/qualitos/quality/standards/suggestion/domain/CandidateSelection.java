package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Le catalogue propose les candidats ; l'IA n'invente aucune correspondance.
 *
 * <p>Une clause cible n'est retenue que si le catalogue la relie à la clause de
 * la preuve et qu'elle appartient à une autre norme adoptée par le client. Les
 * liens « Équivalente » et « Couvre » ouvrent une suggestion ; un lien « Liée »
 * seul est rendu à part, pour être signalé comme trop faible.
 *
 * <p>Le sens de lecture suit la table {@code norm_clause_mapping} (V53), qui se
 * déclare bidirectionnelle : une équivalence ou une liaison vaut dans les deux
 * sens. « Couvre » ne vaut que de la source vers la cible : qu'une clause en
 * couvre une autre ne dit pas que la seconde couvre la première.
 *
 * <p>Un lien nomme une clause ou une exigence : la preuve répond au code de la
 * clause qui la porte et à celui de son exigence, jamais à celui d'une exigence voisine.
 */
public final class CandidateSelection {

    private CandidateSelection() {
    }

    /** Les clauses à soumettre à l'IA, et celles qu'un lien trop faible écarte. */
    public record Result(List<Candidate> proposable, List<Candidate> tooWeak) {
    }

    public static Result select(ClauseKey evidenceClause, ClauseKey evidenceRequirement,
                                List<CatalogueLink> links, Set<String> adoptedStandardCodes) {
        Map<ClauseKey, Candidate> strongest = new LinkedHashMap<>();
        for (CatalogueLink link : links) {
            ClauseKey source = evidenceClause;
            ClauseKey target = targetOf(source, link);
            if (target == null) {
                source = evidenceRequirement;
                target = targetOf(source, link);
            }
            if (target == null
                    || target.standardCode().equals(evidenceClause.standardCode())
                    || !adoptedStandardCodes.contains(target.standardCode())) {
                continue;
            }
            strongest.merge(target, new Candidate(source, target, link.type(), link.confidence()),
                    CandidateSelection::stronger);
        }
        List<Candidate> proposable = new ArrayList<>();
        List<Candidate> tooWeak = new ArrayList<>();
        strongest.values().forEach(c ->
                (c.type().opensASuggestion() ? proposable : tooWeak).add(c));
        return new Result(List.copyOf(proposable), List.copyOf(tooWeak));
    }

    /** Ce que ce lien désigne depuis ce code de la preuve, ou {@code null} s'il ne le nomme pas. */
    static ClauseKey targetOf(ClauseKey evidenceCode, CatalogueLink link) {
        if (link.source().equals(evidenceCode)) {
            return link.target();
        }
        if (link.target().equals(evidenceCode) && link.type() != CatalogueLinkType.COVERS) {
            return link.source();
        }
        return null;
    }

    /** Le type le plus fort l'emporte ; à type égal, l'indice le plus haut. */
    private static Candidate stronger(Candidate a, Candidate b) {
        if (a.type() != b.type()) {
            return a.type().ordinal() < b.type().ordinal() ? a : b;
        }
        return a.confidence() >= b.confidence() ? a : b;
    }
}
