package com.openlab.qualitos.quality.nonconformity.export.domain;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Les colonnes qu'une extraction d'écarts peut porter — et la liste close de ce
 * qu'elle peut porter.
 *
 * <p><b>C'est une liste blanche, et c'est son rôle.</b> Le demandeur choisit
 * ses colonnes, donc il envoie des noms ; les faire correspondre à des champs
 * par réflexion, ou les coller dans une requête, laisserait extraire ce que
 * l'écran ne montre pas. Ici un nom inconnu est refusé, et rien d'autre que ces
 * dix-sept valeurs ne peut sortir.
 *
 * <p><b>AUCUN LIBELLÉ ICI.</b> Ces constantes sont des codes, jamais du texte à
 * lire : les en-têtes et les valeurs codées sont fournis par le demandeur, qui
 * les a dans sa langue ({@link NcExportLabels}).
 *
 * <p>L'ORDRE DU FICHIER EST CELUI DE CETTE ÉNUMÉRATION, jamais celui des cases
 * cochées : deux extractions des mêmes colonnes se comparent alors colonne par
 * colonne, et une macro écrite sur l'une lit l'autre.
 */
public enum NcExportColumn {

    REFERENCE(Nature.TEXTE, NcExportRow::reference),
    TITLE(Nature.TEXTE, NcExportRow::title),
    /** Nul sur un constat interne : seule une réclamation a un client. */
    CUSTOMER(Nature.TEXTE, NcExportRow::customerName),
    CATEGORY(Nature.CODE, NcExportRow::category),
    /**
     * La nature fine de l'écart.
     *
     * <p>TEXTE et non CODE : son libellé ne vient pas d'une table de traduction
     * mais du CATALOGUE DU CLIENT, que chaque client règle lui-même
     * (ADR 0103). Il est donc déjà résolu dans la ligne.
     */
    SUBCATEGORY(Nature.TEXTE, NcExportRow::subcategory),
    SEVERITY(Nature.CODE, NcExportRow::severity),
    STATUS(Nature.CODE, NcExportRow::status),
    ORIGIN(Nature.CODE, NcExportRow::origin),
    PRODUCT(Nature.TEXTE, NcExportRow::product),
    BATCH(Nature.TEXTE, NcExportRow::batchNumber),
    REPORTER(Nature.TEXTE, NcExportRow::reporterName),
    DETECTED_AT(Nature.TEXTE, r -> jour(r.detectedAt())),
    CREATED_AT(Nature.TEXTE, r -> jour(r.createdAt())),
    DESCRIPTION(Nature.TEXTE, NcExportRow::description),
    ROOT_CAUSE(Nature.TEXTE, NcExportRow::rootCause),
    RESOLVED_AT(Nature.TEXTE, r -> jour(r.resolvedAt())),
    CLOSED_AT(Nature.TEXTE, r -> jour(r.closedAt()));

    /** Ce que la cellule contient : du texte déjà lisible, ou un code à traduire. */
    private enum Nature { TEXTE, CODE }

    /**
     * Le fuseau des dates.
     *
     * <p>Un instant rendu en UTC décale la date d'une journée entière pour tout
     * ce qui est saisi en soirée : l'écart détecté le 3 au soir se lirait « 2 ».
     */
    private static final ZoneId ZONE = ZoneId.of("Europe/Paris");

    /**
     * ISO 8601, et non un format national.
     *
     * <p>{@code 2026-12-03} ne dépend d'aucune langue, ne confond jamais le
     * jour et le mois — {@code 03/12} contre {@code 12/03} — et se TRIE
     * correctement comme texte dans un tableur, ce qu'aucun format national ne
     * fait. C'est la seule écriture qu'on puisse figer ici sans y figer une
     * langue.
     */
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ISO_LOCAL_DATE;

    private static final Map<String, NcExportColumn> PAR_NOM = parNom();

    private final Nature nature;
    private final Function<NcExportRow, String> valeur;

    NcExportColumn(Nature nature, Function<NcExportRow, String> valeur) {
        this.nature = nature;
        this.valeur = valeur;
    }

    private static Map<String, NcExportColumn> parNom() {
        Map<String, NcExportColumn> m = new LinkedHashMap<>();
        for (NcExportColumn c : values()) {
            m.put(c.name(), c);
        }
        return Map.copyOf(m);
    }

    /** La cellule de cet écart, mise dans les mots du demandeur. */
    public String cell(NcExportRow row, NcExportLabels labels) {
        String brut = valeur.apply(row);
        return nature == Nature.CODE ? labels.value(brut) : brut;
    }

    /**
     * La colonne de ce nom, si elle existe.
     *
     * <p>Insensible à la casse et aux espaces : le nom vient d'une requête, ou
     * se recopie à la main. Rendre vide plutôt que lever : c'est l'appelant qui
     * sait s'il refuse tout ou s'il ignore l'inconnu.
     */
    public static Optional<NcExportColumn> parse(String nom) {
        if (nom == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(PAR_NOM.get(nom.trim().toUpperCase(Locale.ROOT)));
    }

    /** Les noms acceptés, pour les dire quand on refuse. */
    public static String nomsAcceptes() {
        return String.join(", ", Arrays.stream(values()).map(Enum::name).toList());
    }

    private static String jour(Instant instant) {
        return instant == null ? null : JOUR.format(instant.atZone(ZONE).toLocalDate());
    }
}
