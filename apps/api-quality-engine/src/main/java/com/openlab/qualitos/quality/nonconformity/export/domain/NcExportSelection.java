package com.openlab.qualitos.quality.nonconformity.export.domain;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Les colonnes retenues pour une extraction.
 *
 * <p>C'est ici que tient l'invariant de la fonctionnalité : <b>une extraction
 * porte au moins une colonne, et seulement des colonnes connues</b>. Le mettre
 * sur cet objet plutôt que dans le service empêche un second appelant de le
 * contourner — l'écran coche des cases, mais l'URL s'écrit à la main.
 */
public final class NcExportSelection {

    private final List<NcExportColumn> colonnes;

    private NcExportSelection(List<NcExportColumn> colonnes) {
        this.colonnes = colonnes;
    }

    /**
     * La sélection faite de ces noms de colonnes.
     *
     * <p>Dédoublonnée, et remise dans l'ordre de l'énumération : deux fois la
     * même case cochée ne produit pas deux colonnes identiques, et le fichier
     * ne dépend pas de l'ordre où les cases ont été cliquées.
     *
     * @throws NcExportException si la liste est vide, ou si un nom est inconnu
     */
    public static NcExportSelection of(List<String> noms) {
        if (noms == null || noms.isEmpty()) {
            throw new NcExportException(
                    "Aucune colonne choisie.",
                    List.of("Cochez au moins une colonne a extraire : un classeur "
                            + "sans colonne ne dit rien."));
        }
        List<String> inconnus = new ArrayList<>();
        EnumSet<NcExportColumn> retenues = EnumSet.noneOf(NcExportColumn.class);
        for (String nom : noms) {
            NcExportColumn.parse(nom).ifPresentOrElse(retenues::add, () -> inconnus.add(String.valueOf(nom)));
        }
        if (!inconnus.isEmpty()) {
            // ON REFUSE TOUT, on n'ignore pas l'inconnu : extraire silencieusement
            // seize colonnes sur dix-sept demandees rend un fichier qu'on croit
            // complet. Les noms acceptes sont dits, parce que le refus doit
            // pouvoir se corriger sans lire le code.
            throw new NcExportException(
                    "Colonne inconnue : " + String.join(", ", inconnus) + ".",
                    List.of("Reprenez l'extraction depuis la fenetre de choix des "
                            + "colonnes. Colonnes acceptees : " + NcExportColumn.nomsAcceptes() + "."));
        }
        // EnumSet itere dans l'ordre de declaration : c'est ce qui fixe l'ordre
        // des colonnes du fichier.
        return new NcExportSelection(List.copyOf(new ArrayList<>(retenues)));
    }

    /** Toutes les colonnes : ce que propose la fenêtre quand rien n'a été décoché. */
    public static NcExportSelection all() {
        return new NcExportSelection(List.of(NcExportColumn.values()));
    }

    public List<NcExportColumn> columns() {
        return colonnes;
    }

    /**
     * Les en-têtes, dans l'ordre des colonnes, dans les mots du demandeur.
     *
     * <p>Pas de libellé par défaut en français : c'est tout l'objet de
     * {@link NcExportLabels}.
     */
    public List<String> headers(NcExportLabels labels) {
        return colonnes.stream().map(labels::header).toList();
    }

    /** Cet écart, réduit aux colonnes retenues et mis dans ces mots. */
    public List<String> cells(NcExportRow row, NcExportLabels labels) {
        List<String> cellules = new ArrayList<>(colonnes.size());
        for (NcExportColumn colonne : colonnes) {
            cellules.add(colonne.cell(row, labels));
        }
        return cellules;
    }
}
