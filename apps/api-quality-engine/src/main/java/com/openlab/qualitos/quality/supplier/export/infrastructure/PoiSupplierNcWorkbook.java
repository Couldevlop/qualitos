package com.openlab.qualitos.quality.supplier.export.infrastructure;

import com.openlab.qualitos.quality.export.TableWorkbook;
import com.openlab.qualitos.quality.supplier.export.application.SupplierNcWorkbookPort;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Le classeur, écrit par le rendu PARTAGÉ.
 *
 * <p>{@code TableWorkbook} tient ce qui protège le fichier : une cellule reste
 * du texte même si elle commence par {@code =}, sans quoi le tableur qui
 * l'ouvre l'interpréterait comme une formule.
 */
@Component("supplierNcExportWorkbookAdapter")
public class PoiSupplierNcWorkbook implements SupplierNcWorkbookPort {

    @Override
    public byte[] render(String sheetName, List<String> headers, List<List<String>> rows) {
        return TableWorkbook.build(sheetName, headers, rows);
    }
}
