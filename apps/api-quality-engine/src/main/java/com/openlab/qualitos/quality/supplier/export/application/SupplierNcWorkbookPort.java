package com.openlab.qualitos.quality.supplier.export.application;

import java.util.List;

/** Comment un tableau de texte devient un classeur. Réalisé dans {@code infrastructure}. */
public interface SupplierNcWorkbookPort {

    byte[] render(String sheetName, List<String> headers, List<List<String>> rows);
}
