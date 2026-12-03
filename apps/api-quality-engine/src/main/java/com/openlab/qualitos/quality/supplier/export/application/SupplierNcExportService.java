package com.openlab.qualitos.quality.supplier.export.application;

import com.openlab.qualitos.quality.export.domain.ExportLabels;
import com.openlab.qualitos.quality.export.domain.ExportLimits;
import com.openlab.qualitos.quality.export.domain.ExportSelection;
import com.openlab.qualitos.quality.supplier.export.domain.SupplierNcExportColumn;
import com.openlab.qualitos.quality.supplier.export.domain.SupplierNcExportRow;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * EXTRAIRE UN REGISTRE D'ÉCARTS FOURNISSEURS en classeur.
 *
 * <p>Une classe simple, sans annotation de cadre : câblée par
 * {@code SupplierNcExportBeanConfiguration}, elle se vérifie avec des ports
 * simulés, sans démarrer Spring (§18.3 #5).
 *
 * <p>Elle ne porte AUCUN mot destiné à être lu : les en-têtes et les libellés
 * de valeurs entrent par {@link ExportLabels}, fournis par celui qui demande
 * l'extraction, parce que lui seul sait dans quelle langue il lit.
 */
public class SupplierNcExportService {

    private final SupplierNcExportRowsPort rows;
    private final SupplierNcWorkbookPort workbook;
    private final SupplierTenantProvider tenants;

    public SupplierNcExportService(SupplierNcExportRowsPort rows, SupplierNcWorkbookPort workbook,
                                   SupplierTenantProvider tenants) {
        this.rows = rows;
        this.workbook = workbook;
        this.tenants = tenants;
    }

    public byte[] export(List<String> colonnes, SupplierNcExportFilter filter,
                         ExportLabels labels, String sheetName) {
        // LA SELECTION D'ABORD : inutile de lire vingt mille ecarts pour
        // decouvrir ensuite qu'aucune colonne n'etait cochee.
        ExportSelection<SupplierNcExportRow, SupplierNcExportColumn> selection =
                ExportSelection.of(SupplierNcExportColumn.class, colonnes);
        UUID tenantId = tenants.requireTenantId();

        // UNE LIGNE DE PLUS QUE LA BORNE : seule facon de distinguer
        // « exactement la borne » -- qu'on extrait -- de « il y en a plus » --
        // qu'on refuse.
        List<SupplierNcExportRow> lignes =
                rows.rows(tenantId, filter, ExportLimits.MAX_LIGNES + 1);
        ExportLimits.refuseSiTropDeLignes(lignes.size(), "ecarts fournisseurs");

        List<List<String>> cellules = new ArrayList<>(lignes.size());
        for (SupplierNcExportRow ligne : lignes) {
            cellules.add(selection.cells(ligne, labels));
        }
        return workbook.render(sheetName, selection.headers(labels), cellules);
    }
}
