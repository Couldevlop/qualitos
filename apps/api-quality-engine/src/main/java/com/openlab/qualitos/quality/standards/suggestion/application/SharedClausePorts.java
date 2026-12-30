package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.Requirement;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Les ports sortants de la recherche des normes qui partagent une clause (ADR 0183). */
public final class SharedClausePorts {

    private SharedClausePorts() {
    }

    /** L'exigence et la clause qui la porte, telles que le catalogue de correspondances les nomme. */
    public record Located(ClauseKey clause, ClauseKey requirement) {
    }

    /** Les clauses et les exigences des normes adoptées par le client courant. */
    public interface ClauseReader {

        /** Vide si l'adoption n'est pas au client courant, ou si l'exigence n'est pas de sa norme. */
        Optional<Located> locate(UUID adoptionId, UUID requirementId);

        /** Les exigences que ce code désigne : celles de la clause, à défaut l'exigence de ce code. */
        List<Requirement> requirementsUnder(UUID adoptionId, String code);
    }

    /** Rapproche une exigence de celles d'autres normes, par leur texte. */
    public interface ReciprocalMatcher {

        /**
         * Une norme n'est rendue que si l'exigence y a une voisine dont elle est, elle aussi,
         * la plus proche dans sa propre norme.
         *
         * @param norm   toutes les exigences de la norme de départ
         * @param others les exigences des normes à comparer, par adoption
         * @return l'exigence voisine, par adoption
         */
        Map<UUID, UUID> match(UUID requirementId, List<Requirement> norm, Map<UUID, List<Requirement>> others);
    }

    /** Pose la même pièce sur des exigences choisies par la personne. */
    public interface EvidenceLinker {

        /** @return le nombre de preuves créées : une exigence déjà prouvée par ce fichier est sautée */
        int link(UUID adoptionId, Collection<UUID> requirementIds, UUID documentId, String note, UUID actorId);
    }
}
