package com.openlab.qualitos.quality.nonconformity.export.application;

import com.openlab.qualitos.quality.nonconformity.export.domain.NcExportRow;

import java.util.List;
import java.util.UUID;

/**
 * Les écarts à extraire, déjà mis en mots.
 *
 * <p>Déclaré ici par celui qui s'en sert, réalisé dans {@code infrastructure}
 * (§18.3 #3). L'implémentation porte DEUX responsabilités que la signature ne
 * montre pas et que son banc doit tenir :
 *
 * <ul>
 *   <li>le client vient du jeton, jamais du corps de la requête (§18.2 #2) ;</li>
 *   <li>la portée de lecture s'applique (ADR 0081) : un lecteur restreint à ses
 *       propres déclarations n'extrait pas celles des autres. Une extraction
 *       est un accès aux données, et le fichier sort du système — c'est
 *       l'endroit où une portée oubliée coûte le plus cher.</li>
 * </ul>
 */
public interface NcExportRowsPort {

    /**
     * @param limite le nombre maximum de lignes à rendre ; l'appelant demande
     *               une de plus que ce qu'il accepte, pour distinguer « pile la
     *               limite » de « il y en a davantage »
     */
    List<NcExportRow> rows(UUID tenantId, NcExportFilter filter, int limite);
}
