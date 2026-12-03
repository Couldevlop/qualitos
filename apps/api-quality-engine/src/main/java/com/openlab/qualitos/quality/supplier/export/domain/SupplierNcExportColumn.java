package com.openlab.qualitos.quality.supplier.export.domain;

import com.openlab.qualitos.quality.export.domain.ExportColumn;
import com.openlab.qualitos.quality.export.domain.ExportLabels;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;

/**
 * LES COLONNES EXTRACTIBLES d'un registre d'écarts fournisseurs.
 *
 * <p>Une énumération, parce qu'une énumération EST la liste blanche : un nom
 * reçu d'une requête ne peut désigner qu'une colonne prévue, et l'ordre de
 * déclaration ci-dessous fixe l'ordre des colonnes du fichier — un classeur
 * dont les colonnes bougent d'une extraction à l'autre ne se compare pas.
 *
 * <p>Trois natures, et la distinction porte :
 * <ul>
 *   <li>{@code TEXTE} sort tel quel ;</li>
 *   <li>{@code CODE} passe par la table de libellés du demandeur — c'est ce
 *       qui rend « Ouverte » là où l'écran dit « Ouverte », dans la langue de
 *       qui regarde ;</li>
 *   <li>{@code BOOLEEN} se ramène à {@code YES} / {@code NO}, puis suit le même
 *       chemin que les codes. Écrire « Oui » ici figerait le français dans le
 *       serveur, qui n'a aucune table de traduction.</li>
 * </ul>
 */
public enum SupplierNcExportColumn implements ExportColumn<SupplierNcExportRow> {

    REFERENCE(Nature.TEXTE, SupplierNcExportRow::reference),
    SUPPLIER_CODE(Nature.TEXTE, SupplierNcExportRow::supplierCode),
    SUPPLIER_NAME(Nature.TEXTE, SupplierNcExportRow::supplierName),
    LOT(Nature.TEXTE, SupplierNcExportRow::lotReference),
    PART_NUMBER(Nature.TEXTE, SupplierNcExportRow::partNumber),
    PART_QUANTITY(Nature.TEXTE, r -> nombre(r.partQuantity())),
    DESCRIPTION(Nature.TEXTE, SupplierNcExportRow::description),
    SEVERITY(Nature.CODE, SupplierNcExportRow::severity),
    STATUS(Nature.CODE, SupplierNcExportRow::status),
    DETECTED_ON(Nature.TEXTE, r -> jour(r.detectedOn())),
    RESOLVED_ON(Nature.TEXTE, r -> jour(r.resolvedOn())),
    RESOLUTION(Nature.TEXTE, SupplierNcExportRow::resolution),
    EIGHT_D_REQUESTED(Nature.CODE, r -> ouiNon(r.eightDRequested())),
    EIGHT_D_RECEIVED(Nature.CODE, r -> ouiNon(r.eightDReceived())),
    DOCUMENT_COUNT(Nature.TEXTE, r -> Long.toString(r.documentCount())),
    CREATED_AT(Nature.TEXTE, r -> r.createdAt() == null ? null : r.createdAt().toString());

    private enum Nature { TEXTE, CODE }

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ISO_LOCAL_DATE;

    private final Nature nature;
    private final Function<SupplierNcExportRow, String> valeur;

    SupplierNcExportColumn(Nature nature, Function<SupplierNcExportRow, String> valeur) {
        this.nature = nature;
        this.valeur = valeur;
    }

    @Override
    public String cell(SupplierNcExportRow row, ExportLabels labels) {
        String brut = valeur.apply(row);
        return nature == Nature.CODE ? labels.value(brut) : brut;
    }

    /**
     * Une date de calendrier, en ISO.
     *
     * <p>Aucun fuseau n'intervient : {@code detectedOn} et {@code resolvedOn}
     * sont des {@code LocalDate} — un jour constaté, pas un instant. Les
     * convertir aurait pu décaler le jour d'un cran.
     */
    private static String jour(LocalDate date) {
        return date == null ? null : JOUR.format(date);
    }

    private static String nombre(Integer valeur) {
        return valeur == null ? null : Integer.toString(valeur);
    }

    /**
     * Un booléen en code, pas en mot.
     *
     * <p>{@code YES} / {@code NO} rejoignent la table de libellés du demandeur,
     * où {@code common.yes} et {@code common.no} existent déjà dans les six
     * langues de l'application.
     */
    private static String ouiNon(boolean valeur) {
        return valeur ? "YES" : "NO";
    }
}
