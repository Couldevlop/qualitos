package com.openlab.qualitos.quality.procedure.application;

import java.util.List;

/**
 * Recherche web à sens unique (ADR 0167) : la requête ne se compose que de codes de
 * listes fermées — jamais d'un texte saisi, d'un extrait de la GED ni d'une sortie de
 * modèle. Les résultats sont des données non fiables : titre, adresse et extrait,
 * nettoyés, à citer comme sources sans jamais être suivis.
 */
public interface WebSearchPort {

    List<WebResult> search(WebSearchQuery query);

    /** Les seuls critères transmis : des codes, que l'ai-service revalide. */
    record WebSearchQuery(List<String> referentialCodes, String categoryCode, String subcategoryCode,
                          String sectorCode, String typeCode) {}

    /** Un résultat, tel que le moteur l'a décrit. */
    record WebResult(String title, String url, String snippet) {}
}
