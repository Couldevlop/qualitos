package com.openlab.qualitos.quality.procedure.application;

import java.util.List;

/**
 * Les passages de la GED du client qui éclairent la rédaction d'une procédure.
 * L'adaptateur alimente au besoin l'index RAG du client avec ses documents publiés,
 * puis l'interroge. Une panne rend une liste vide : la GED enrichit la rédaction,
 * elle ne la conditionne pas.
 */
public interface GedGroundingPort {

    List<GroundingPassage> passages(String query, int limit);

    /** Un passage cité, avec le document d'où il vient. */
    record GroundingPassage(String documentCode, String documentTitle, String excerpt, double score) {}
}
