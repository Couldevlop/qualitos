package com.openlab.qualitos.quality.standards.suggestion.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Les ports sortants de la proposition d'exigences au dépôt d'une preuve (ADR 0181). */
public final class RequirementProposalPorts {

    private RequirementProposalPorts() {
    }

    /** Une exigence de la norme ouverte, telle que le catalogue la publie. */
    public record Requirement(UUID id, String code, String clauseTitle, String text) {
    }

    /**
     * Les exigences d'une norme.
     *
     * @param aiTextAllowed faux si leur texte ne doit pas être envoyé à l'IA (ADR 0182)
     */
    public record NormRequirements(boolean aiTextAllowed, List<Requirement> requirements) {
    }

    /** Les exigences de la norme qu'une adoption du client courant désigne. */
    public interface RequirementCatalog {

        /** Vide si l'adoption n'existe pas chez le client courant. */
        Optional<NormRequirements> requirementsOf(UUID adoptionId);
    }

    /** Le texte d'un fichier reçu, lu en mémoire : rien n'est enregistré. */
    public interface FileTextReader {

        /** Vide si le format est illisible ou si le fichier ne contient pas de texte. */
        Optional<List<String>> read(String contentType, byte[] content);
    }

    /** Classe les exigences de la plus proche du document à la plus éloignée. */
    public interface RequirementRanker {

        List<UUID> closest(String documentOpening, List<Requirement> requirements, int limit);
    }
}
