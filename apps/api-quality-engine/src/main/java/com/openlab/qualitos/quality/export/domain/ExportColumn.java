package com.openlab.qualitos.quality.export.domain;

/**
 * Une colonne extractible : ce qu'elle va chercher dans une ligne.
 *
 * <p>Implémentée par une énumération, parce qu'une énumération EST la liste
 * blanche : un nom reçu d'une requête ne peut désigner qu'une colonne prévue,
 * et l'ordre de déclaration fixe l'ordre des colonnes du fichier.
 *
 * <p>Rend du TEXTE, toujours : une cellule de tableur qui commencerait par
 * {@code =} serait interprétée comme une formule par le tableur qui l'ouvre.
 *
 * @param <R> la ligne lue — un enregistrement du domaine, jamais une entité
 *            de persistance.
 */
public interface ExportColumn<R> {

    /**
     * La cellule de cette colonne pour cette ligne.
     *
     * <p>Les libellés entrent par paramètre, et ne sont jamais lus d'un
     * contexte statique : c'est ce qui rend une colonne vérifiable sans
     * requête, sans client et sans langue courante.
     */
    String cell(R row, ExportLabels labels);
}
