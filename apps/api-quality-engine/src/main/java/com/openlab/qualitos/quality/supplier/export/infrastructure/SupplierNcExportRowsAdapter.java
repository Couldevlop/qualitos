package com.openlab.qualitos.quality.supplier.export.infrastructure;

import com.openlab.qualitos.quality.supplier.SupplierDto;
import com.openlab.qualitos.quality.supplier.SupplierService;
import com.openlab.qualitos.quality.supplier.export.application.SupplierNcExportFilter;
import com.openlab.qualitos.quality.supplier.export.application.SupplierNcExportRowsPort;
import com.openlab.qualitos.quality.supplier.export.domain.SupplierNcExportRow;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Les écarts fournisseurs à extraire, lus par la LISTE elle-même.
 *
 * <p><b>Aucune seconde requête écrite à la main.</b> L'extraction doit rendre
 * exactement ce que l'écran montre : mêmes filtres, même client issu du jeton,
 * même tri. Réécrire ici la spécification de la liste aurait donné deux
 * filtrages à maintenir, et le jour où l'un des deux change, le fichier cesse
 * silencieusement de correspondre à la liste — un écart qu'une extraction ne
 * permet pas de remarquer, puisqu'elle part par courriel.
 *
 * <p>Le tri vient aussi de la liste ({@code withDefaultSort} : les plus
 * récentes d'abord), ce qui rend deux extractions comparables.
 */
@Component("supplierNcExportRowsAdapter")
public class SupplierNcExportRowsAdapter implements SupplierNcExportRowsPort {

    private final SupplierService suppliers;

    public SupplierNcExportRowsAdapter(SupplierService suppliers) {
        this.suppliers = suppliers;
    }

    @Override
    public List<SupplierNcExportRow> rows(UUID tenantId, SupplierNcExportFilter filter, int limite) {
        List<SupplierDto.NonConformityResponse> ecarts = suppliers.listAllNonConformities(
                filter.supplierId(), filter.status(), filter.severity(),
                PageRequest.of(0, limite)).getContent();

        List<SupplierNcExportRow> lignes = new ArrayList<>(ecarts.size());
        for (SupplierDto.NonConformityResponse nc : ecarts) {
            lignes.add(new SupplierNcExportRow(
                    nc.reference(),
                    nc.supplierCode(),
                    nc.supplierName(),
                    nc.lotReference(),
                    nc.partNumber(),
                    nc.partQuantity(),
                    nc.description(),
                    // EN CODE BRUT : c'est le demandeur qui fournit les mots,
                    // parce que lui seul sait dans quelle langue il lit.
                    nc.severity() == null ? null : nc.severity().name(),
                    nc.status() == null ? null : nc.status().name(),
                    nc.detectedOn(),
                    nc.resolvedOn(),
                    nc.resolution(),
                    nc.eightDRequested(),
                    nc.eightDReceived(),
                    nc.documentCount(),
                    nc.createdAt()));
        }
        return List.copyOf(lignes);
    }
}
