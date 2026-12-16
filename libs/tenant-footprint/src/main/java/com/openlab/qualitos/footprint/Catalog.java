package com.openlab.qualitos.footprint;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Ce que le catalogue d'une base dit de ses tables : leur nom, le type de leur
 * colonne {@code tenant_id} quand elles en ont une, et les clés étrangères qui
 * les relient.
 *
 * <p>C'est une image figée, lue une fois ({@link PostgresCatalogReader}) ou
 * écrite à la main dans un test : le plan ({@link FootprintPlanner}) ne parle
 * jamais à la base, il ne raisonne que sur cette image.
 */
public record Catalog(List<Table> tables, List<ForeignKey> foreignKeys) {

    private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]{0,62}");

    public Catalog {
        tables = List.copyOf(Objects.requireNonNull(tables, "tables"));
        foreignKeys = List.copyOf(Objects.requireNonNull(foreignKeys, "foreignKeys"));
    }

    /**
     * Une table du schéma.
     *
     * @param name             son nom, en minuscules
     * @param tenantColumnType le type de sa colonne {@code tenant_id}, ou
     *                         {@code null} si elle n'en a pas
     */
    public record Table(String name, String tenantColumnType) {
        public Table {
            requireIdentifier(name);
        }

        public boolean hasTenantColumn() {
            return tenantColumnType != null;
        }
    }

    /**
     * Une clé étrangère : les colonnes de {@code child} qui désignent une ligne
     * de {@code parent}.
     *
     * @param onDelete     l'action déclarée à la suppression du parent
     * @param nullable     vrai si TOUTES les colonnes de l'enfant acceptent NULL
     */
    public record ForeignKey(String name, String child, List<String> childColumns,
                             String parent, List<String> parentColumns,
                             OnDelete onDelete, boolean nullable) {
        public ForeignKey {
            Objects.requireNonNull(name, "name");
            requireIdentifier(child);
            requireIdentifier(parent);
            childColumns = List.copyOf(childColumns);
            parentColumns = List.copyOf(parentColumns);
            if (childColumns.isEmpty() || childColumns.size() != parentColumns.size()) {
                throw new IllegalArgumentException("clé étrangère " + name + " : colonnes incohérentes");
            }
            childColumns.forEach(Catalog::requireIdentifier);
            parentColumns.forEach(Catalog::requireIdentifier);
            Objects.requireNonNull(onDelete, "onDelete");
        }

        public boolean selfReference() {
            return child.equals(parent);
        }
    }

    /** L'action d'une clé étrangère à la suppression de la ligne désignée. */
    public enum OnDelete {
        NO_ACTION, RESTRICT, CASCADE, SET_NULL, SET_DEFAULT;

        /** Traduit le code de {@code pg_constraint.confdeltype}. */
        public static OnDelete fromPostgresCode(String code) {
            return switch (code) {
                case "a" -> NO_ACTION;
                case "r" -> RESTRICT;
                case "c" -> CASCADE;
                case "n" -> SET_NULL;
                case "d" -> SET_DEFAULT;
                default -> throw new IllegalArgumentException("action de clé étrangère inconnue : " + code);
            };
        }
    }

    /**
     * Les noms entrent dans du SQL (entre guillemets) : on n'accepte que ce
     * qu'un schéma de migration produit, pour qu'aucun nom ne puisse fermer la
     * citation.
     */
    static String requireIdentifier(String name) {
        if (name == null || !IDENTIFIER.matcher(name).matches()) {
            throw new IllegalArgumentException("identifiant SQL refusé : " + name);
        }
        return name;
    }
}
