package com.openlab.qualitos.quality.nonconformity.export.infrastructure;

import com.openlab.qualitos.quality.export.TableWorkbook;
import com.openlab.qualitos.quality.nonconformity.export.application.NcWorkbookPort;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Le rendu .xlsx, par la brique de rendu partagée.
 *
 * <p>Deux lignes : c'est le signe que le port est à la bonne place. Le service
 * décide quelles colonnes et quelles lignes ; Apache POI reste un détail que ni
 * le domaine ni l'application ne connaissent.
 */
@Component("ncExportWorkbookAdapter")
public class PoiNcWorkbook implements NcWorkbookPort {

    @Override
    public byte[] render(String sheetName, List<String> headers, List<List<String>> rows) {
        return TableWorkbook.build(sheetName, headers, rows);
    }
}
