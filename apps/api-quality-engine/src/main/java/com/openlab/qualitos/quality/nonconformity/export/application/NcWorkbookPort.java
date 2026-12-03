package com.openlab.qualitos.quality.nonconformity.export.application;

import java.util.List;

/**
 * Le rendu du classeur.
 *
 * <p>Un port, parce qu'Apache POI est un détail d'infrastructure : le service
 * décide QUELLES colonnes et QUELLES lignes, pas dans quel format d'octets. Le
 * service se teste donc sans écrire un seul fichier.
 */
public interface NcWorkbookPort {

    byte[] render(String sheetName, List<String> headers, List<List<String>> rows);
}
