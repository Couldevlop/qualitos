package com.openlab.qualitos.quality.nonconformity.export.application;

import com.openlab.qualitos.quality.export.domain.ExportLabels;
import com.openlab.qualitos.quality.export.domain.ExportRefusedException;
import com.openlab.qualitos.quality.export.domain.ExportSelection;
import com.openlab.qualitos.quality.nonconformity.export.domain.NcExportColumn;
import com.openlab.qualitos.quality.nonconformity.export.domain.NcExportRow;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * L'extraction d'un registre d'écarts en classeur.
 *
 * <p>Classe simple, sans annotation de cadre : c'est le
 * {@code NcExportBeanConfiguration} qui la câble, et le contrôleur qui porte la
 * transaction (§18.3 #5).
 */
public class NcExportService {

    /**
     * Le nombre de lignes au-delà duquel on refuse plutôt que de tronquer.
     *
     * <p>UN FICHIER TRONQUÉ EST PIRE QU'UN REFUS : il s'ouvre, il se lit, ses
     * totaux sont faux et rien ne le dit. Le refus, lui, nomme le geste —
     * filtrer — et le registre complet reste accessible par la liste.
     *
     * <p>La borne protège aussi la mémoire : tout le classeur se construit en
     * mémoire avant d'être envoyé.
     */
    public static final int MAX_LIGNES = 20_000;

    private final NcExportRowsPort rows;
    private final NcWorkbookPort workbook;
    private final TenantProvider tenants;

    public NcExportService(NcExportRowsPort rows, NcWorkbookPort workbook, TenantProvider tenants) {
        this.rows = rows;
        this.workbook = workbook;
        this.tenants = tenants;
    }

    /**
     * Le classeur des écarts que montre ce filtre, réduits à ces colonnes.
     *
     * <p>{@code labels} porte les mots du demandeur — en-têtes et valeurs
     * codées — parce qu'aucun libellé n'est écrit dans ce module : l'application
     * se lit en six langues et ses traductions vivent dans le front.
     *
     * @throws ExportRefusedException si aucune colonne n'est retenue, si l'une est
     *                           inconnue, ou s'il y a trop de lignes
     */
    public byte[] export(List<String> colonnes, NcExportFilter filter,
                         ExportLabels labels, String sheetName) {
        // LA SELECTION D'ABORD : inutile de charger vingt mille ecarts pour
        // decouvrir ensuite qu'aucune colonne n'etait cochee.
        ExportSelection<NcExportRow, NcExportColumn> selection =
                ExportSelection.of(NcExportColumn.class, colonnes);
        UUID tenantId = tenants.requireTenantId();

        // UNE LIGNE DE PLUS QUE LA BORNE : c'est la seule facon de distinguer
        // « exactement vingt mille ecarts » -- qu'on extrait -- de « il y en a
        // plus » -- qu'on refuse. Compter d'abord par une requete separee
        // laisserait le registre changer entre le comptage et la lecture.
        List<NcExportRow> lignes = rows.rows(tenantId, filter, MAX_LIGNES + 1);
        if (lignes.size() > MAX_LIGNES) {
            throw new ExportRefusedException(
                    "Trop d'ecarts a extraire.",
                    List.of("Cette extraction depasse " + MAX_LIGNES + " lignes. "
                            + "Restreignez la liste -- par statut, par gravite ou par "
                            + "periode -- puis relancez l'extraction."));
        }

        List<List<String>> cellules = new ArrayList<>(lignes.size());
        for (NcExportRow ligne : lignes) {
            cellules.add(selection.cells(ligne, labels));
        }
        return workbook.render(sheetName, selection.headers(labels), cellules);
    }
}
