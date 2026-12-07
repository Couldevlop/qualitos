package com.openlab.qualitos.quality.export.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * LES COLONNES RETENUES, et l'invariant qui les retient.
 *
 * <p>Deux règles tiennent ici, et elles tiennent pour TOUTES les extractions —
 * c'est pourquoi cette classe est partagée plutôt que recopiée par module :
 *
 * <ol>
 *   <li><b>Aucune colonne choisie se refuse.</b> Un classeur sans colonne ne
 *       dit rien, et le rendre quand même ferait croire que le registre est
 *       vide.</li>
 *   <li><b>Un nom inconnu refuse TOUT.</b> On n'ignore pas l'inconnu :
 *       extraire silencieusement seize colonnes sur dix-sept demandées rend un
 *       fichier qu'on croit complet, et c'est dans un fichier parti par
 *       courriel que le manque se découvrirait.</li>
 * </ol>
 *
 * <p>L'énumération EST la liste blanche : un nom reçu d'une requête ne peut
 * désigner qu'une colonne prévue, et son ordre de déclaration fixe l'ordre des
 * colonnes du fichier — un classeur dont les colonnes bougent d'une extraction
 * à l'autre ne se compare pas.
 *
 * @param <R> la ligne lue
 * @param <C> l'énumération des colonnes de cette extraction
 */
public final class ExportSelection<R, C extends Enum<C> & ExportColumn<R>> {

    private final List<C> colonnes;

    private ExportSelection(List<C> colonnes) {
        this.colonnes = colonnes;
    }

    /**
     * Les colonnes demandées, ou un refus lisible.
     *
     * <p>À appeler AVANT toute lecture de données : refuser après avoir lu
     * vingt mille écarts coûte la lecture pour rien.
     */
    public static <R, C extends Enum<C> & ExportColumn<R>> ExportSelection<R, C> of(
            Class<C> type, List<String> noms) {
        if (noms == null || noms.isEmpty()) {
            throw new ExportRefusedException(
                    "Aucune colonne choisie.",
                    List.of("Cochez au moins une colonne a extraire : un classeur "
                            + "sans colonne ne dit rien."));
        }
        List<String> inconnus = new ArrayList<>();
        EnumSet<C> retenues = EnumSet.noneOf(type);
        for (String nom : noms) {
            parse(type, nom).ifPresentOrElse(retenues::add, () -> inconnus.add(String.valueOf(nom)));
        }
        if (!inconnus.isEmpty()) {
            // Les noms acceptes sont dits, parce qu'un refus doit pouvoir se
            // corriger sans lire le code.
            throw new ExportRefusedException(
                    "Colonne inconnue : " + String.join(", ", inconnus) + ".",
                    List.of("Reprenez l'extraction depuis la fenetre de choix des "
                            + "colonnes. Colonnes acceptees : " + nomsAcceptes(type) + "."));
        }
        // EnumSet itere dans l'ordre de declaration : c'est ce qui fixe l'ordre
        // des colonnes du fichier.
        return new ExportSelection<>(List.copyOf(new ArrayList<>(retenues)));
    }

    /** Toutes les colonnes : ce que vaut une demande qui n'a rien décoché. */
    public static <R, C extends Enum<C> & ExportColumn<R>> ExportSelection<R, C> all(Class<C> type) {
        return new ExportSelection<>(List.of(type.getEnumConstants()));
    }

    public List<C> columns() {
        return colonnes;
    }

    /** La ligne d'en-tête, dans les mots du demandeur. */
    public List<String> headers(ExportLabels labels) {
        return colonnes.stream().map(c -> labels.header(c.name())).toList();
    }

    /** Cette ligne, réduite aux colonnes retenues et mise dans ces mots. */
    public List<String> cells(R row, ExportLabels labels) {
        List<String> cellules = new ArrayList<>(colonnes.size());
        for (C colonne : colonnes) {
            cellules.add(colonne.cell(row, labels));
        }
        return cellules;
    }

    /** Insensible à la casse et aux espaces : la demande vient d'un navigateur. */
    private static <C extends Enum<C>> Optional<C> parse(Class<C> type, String nom) {
        if (nom == null || nom.isBlank()) {
            return Optional.empty();
        }
        String propre = nom.strip().toUpperCase(Locale.ROOT);
        return Arrays.stream(type.getEnumConstants())
                .filter(c -> c.name().equals(propre))
                .findFirst();
    }

    private static <C extends Enum<C>> String nomsAcceptes(Class<C> type) {
        return Arrays.stream(type.getEnumConstants()).map(Enum::name)
                .collect(Collectors.joining(", "));
    }
}
